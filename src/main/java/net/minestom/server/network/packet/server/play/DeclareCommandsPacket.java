package net.minestom.server.network.packet.server.play;

import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.utils.validate.Check;
import org.intellij.lang.annotations.MagicConstant;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

import static net.minestom.server.network.NetworkBuffer.BOOLEAN;
import static net.minestom.server.network.NetworkBuffer.BYTE;
import static net.minestom.server.network.NetworkBuffer.DOUBLE;
import static net.minestom.server.network.NetworkBuffer.FLOAT;
import static net.minestom.server.network.NetworkBuffer.INT;
import static net.minestom.server.network.NetworkBuffer.LONG;
import static net.minestom.server.network.NetworkBuffer.OPT_CHAT;
import static net.minestom.server.network.NetworkBuffer.RAW_BYTES;
import static net.minestom.server.network.NetworkBuffer.STRING;
import static net.minestom.server.network.NetworkBuffer.VAR_INT;
import static net.minestom.server.network.NetworkBuffer.VAR_INT_ARRAY;

public record DeclareCommandsPacket(List<Node> nodes,
                                    int rootIndex) implements ServerPacket.Configuration, ServerPacket.Play {
    public static final int MAX_NODES = Short.MAX_VALUE;

    public DeclareCommandsPacket {
        nodes = List.copyOf(nodes);
    }

    public static final NetworkBuffer.Type<DeclareCommandsPacket> SERIALIZER = NetworkBufferTemplate.template(
            Node.SERIALIZER.list(MAX_NODES), DeclareCommandsPacket::nodes,
            VAR_INT, DeclareCommandsPacket::rootIndex,
            DeclareCommandsPacket::new
    );

    private static final List<String> SUGGESTION_TYPES = List.of(
            "minecraft:ask_server",
            "minecraft:available_sounds",
            "minecraft:summonable_entities",
            "minecraft:post_effects"
    );

    public static final int TYPE_ROOT = 0x00;
    public static final int TYPE_LITERAL = 0x01;
    public static final int TYPE_ARGUMENT = 0x02;
    public static final int NODE_TYPE = TYPE_ROOT | TYPE_LITERAL | TYPE_ARGUMENT;
    public static final int IS_EXECUTABLE = 0x04;
    public static final int HAS_REDIRECT = 0x08;
    public static final int HAS_SUGGESTION_TYPE = 0x10;

    /**
     * A node of the command graph.
     *
     * @param flags           one of {@link #TYPE_ROOT}, {@link #TYPE_LITERAL}, or {@link #TYPE_ARGUMENT}, combined with
     *                        {@link #IS_EXECUTABLE}, {@link #HAS_REDIRECT}, and {@link #HAS_SUGGESTION_TYPE}
     * @param children        the indices of the child nodes in {@link DeclareCommandsPacket#nodes()}
     * @param redirectedNode  the index of the node to redirect to, which is only sent when {@link #HAS_REDIRECT} is set
     * @param name            the literal or argument name, which is only sent for literal and argument nodes
     * @param parser          the argument parser, which must be set for argument nodes
     * @param properties      the encoded parser properties, or null when the parser has none
     * @param suggestionsType the suggestions type identifier, which is only sent when {@link #HAS_SUGGESTION_TYPE} is set
     */
    public record Node(
            @MagicConstant(flags = {TYPE_ROOT, TYPE_LITERAL, TYPE_ARGUMENT, IS_EXECUTABLE, HAS_REDIRECT, HAS_SUGGESTION_TYPE}) byte flags,
            int[] children, int redirectedNode,
            String name, @Nullable ArgumentParserType parser, byte @Nullable [] properties,
            String suggestionsType
    ) {
        private static final int MAX_CHILDREN = 262114;

        public Node {
            Check.argCondition(children.length > MAX_CHILDREN,
                    "Children length {0} is bigger than the maximum allowed {1}", children.length, MAX_CHILDREN);
            children = children.clone();
            properties = properties != null && properties.length > 0 ? properties.clone() : null;
        }

        public static final NetworkBuffer.Type<Node> SERIALIZER = new NetworkBuffer.Type<>() {
            @Override
            public void write(NetworkBuffer writer, Node value) {
                writer.write(BYTE, value.flags);
                writer.write(VAR_INT_ARRAY, value.children);

                if ((value.flags & HAS_REDIRECT) != 0) {
                    writer.write(VAR_INT, value.redirectedNode);
                }

                if (isLiteral(value.flags) || isArgument(value.flags)) {
                    writer.write(STRING, value.name);
                }

                if (isArgument(value.flags)) {
                    writer.write(ArgumentParserType.NETWORK_TYPE, value.parser);
                    if (value.properties != null) {
                        writer.write(RAW_BYTES, value.properties);
                    }
                }

                if ((value.flags & HAS_SUGGESTION_TYPE) != 0) {
                    writer.write(VAR_INT, Math.max(SUGGESTION_TYPES.indexOf(value.suggestionsType), 0));
                }
            }

            @Override
            public Node read(NetworkBuffer reader) {
                final byte flags = reader.read(BYTE);
                final int[] children = reader.read(VAR_INT_ARRAY);
                final int redirectedNode = (flags & HAS_REDIRECT) != 0 ? reader.read(VAR_INT) : 0;
                final String name = isLiteral(flags) || isArgument(flags) ? reader.read(STRING) : "";

                ArgumentParserType parser = null;
                byte[] properties = null;
                if (isArgument(flags)) {
                    parser = reader.read(ArgumentParserType.NETWORK_TYPE);
                    properties = getProperties(reader, parser);
                }

                String suggestionsType = "";
                if ((flags & HAS_SUGGESTION_TYPE) != 0) {
                    final int suggestionType = reader.read(VAR_INT);
                    if (suggestionType < 0 || suggestionType >= SUGGESTION_TYPES.size())
                        throw new IllegalArgumentException("Unsupported suggestion type id: " + suggestionType);
                    suggestionsType = SUGGESTION_TYPES.get(suggestionType);
                }
                //noinspection MagicConstant
                return new Node(flags, children, redirectedNode, name, parser, properties, suggestionsType);
            }
        };

        private static byte[] getProperties(NetworkBuffer reader, ArgumentParserType parser) {
            final Function<Consumer<NetworkBuffer>, byte[]> minMaxExtractor = (via) -> reader.extractBytes((extractor) -> {
                byte flags = extractor.read(BYTE);
                if ((flags & 0x01) == 0x01) {
                    via.accept(extractor); // min
                }
                if ((flags & 0x02) == 0x02) {
                    via.accept(extractor); // max
                }
            });
            return switch (parser) {
                case DOUBLE -> minMaxExtractor.apply(b -> b.read(DOUBLE));
                case INTEGER -> minMaxExtractor.apply(b -> b.read(INT));
                case FLOAT -> minMaxExtractor.apply(b -> b.read(FLOAT));
                case LONG -> minMaxExtractor.apply(b -> b.read(LONG));
                case TIME -> minMaxExtractor.apply(b -> b.read(INT));
                case ENTITY -> reader.extractBytes(b -> b.read(BYTE));
                case SCORE_HOLDER, VEC2, VEC3 -> reader.extractBytes(b -> b.read(BOOLEAN));
                case RESOURCE_OR_TAG, RESOURCE, RESOURCE_SELECTOR -> reader.extractBytes(b -> b.read(STRING));
                case PATTERN -> reader.extractBytes(b -> {
                    b.read(STRING);
                    b.read(OPT_CHAT);
                });
                default -> new byte[0]; // unknown
            };
        }

        private static boolean isLiteral(byte flags) {
            return (flags & TYPE_LITERAL) != 0;
        }

        private static boolean isArgument(byte flags) {
            return (flags & TYPE_ARGUMENT) != 0;
        }

        @Override
        public boolean equals(Object object) {
            if (!(object instanceof Node(byte flags1, int[] children1, int redirectedNode1, String name1,
                                         ArgumentParserType parser1, byte[] properties1, String suggestionsType1))) {
                return false;
            }
            //noinspection MagicConstant
            return flags() == flags1 && Arrays.equals(children(), children1) && redirectedNode() == redirectedNode1 &&
                    Objects.equals(name(), name1) && parser() == parser1 && Arrays.equals(properties(), properties1) &&
                    Objects.equals(suggestionsType(), suggestionsType1);
        }

        @Override
        public int hashCode() {
            int result = flags();
            result = 31 * result + Arrays.hashCode(children());
            result = 31 * result + redirectedNode();
            result = 31 * result + Objects.hashCode(name());
            result = 31 * result + Objects.hashCode(parser());
            result = 31 * result + Arrays.hashCode(properties());
            result = 31 * result + Objects.hashCode(suggestionsType());
            return result;
        }
    }
}
