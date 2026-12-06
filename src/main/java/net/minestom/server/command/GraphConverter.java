package net.minestom.server.command;

import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.arguments.ArgumentCommand;
import net.minestom.server.command.builder.arguments.ArgumentEnum;
import net.minestom.server.command.builder.arguments.ArgumentGroup;
import net.minestom.server.command.builder.arguments.ArgumentLiteral;
import net.minestom.server.command.builder.arguments.ArgumentLoop;
import net.minestom.server.command.builder.arguments.ArgumentWord;
import net.minestom.server.entity.Player;
import net.minestom.server.network.packet.server.play.DeclareCommandsPacket;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

final class GraphConverter {
    private GraphConverter() {
        //no instance
    }

    @Contract("_, _, _ -> new")
    public static DeclareCommandsPacket createPacket(CommandManager manager, Graph graph, @Nullable Player player) {
        List<NodeBuilder> nodes = new ArrayList<>();
        List<BiConsumer<Graph, Integer>> redirects = new ArrayList<>();
        Map<Argument<?>, Integer> argToPacketId = new HashMap<>();
        final AtomicInteger idSource = new AtomicInteger(0);
        final int rootId = append(manager, graph.root(), nodes, redirects, idSource, null, player, argToPacketId)[0];
        for (var r : redirects) {
            r.accept(graph, rootId);
        }
        return new DeclareCommandsPacket(nodes.stream().map(NodeBuilder::build).toList(), rootId);
    }

    private static int[] append(CommandManager manager, Graph.Node graphNode, List<NodeBuilder> to,
                                List<BiConsumer<Graph, Integer>> redirects, AtomicInteger id, @Nullable AtomicInteger redirect,
                                @Nullable Player player, Map<Argument<?>, Integer> argToPacketId) {
        final Graph.Execution execution = graphNode.execution();
        if (player != null && execution != null) {
            if (!execution.test(player)) return new int[0];
        }

        final Argument<?> argument = graphNode.argument();
        // Pick the node type from the unwrapped argument. Generic argument nodes still take their id,
        // parser, properties and suggestions from the outer argument, so a callback set on a wrapper is kept.
        // Enums and restricted words become literal nodes, so their suggestion callbacks are not sent.
        final Argument<?> packetArgument = Argument.unwrap(argument);
        final List<Graph.Node> children = graphNode.next();

        final NodeBuilder node = new NodeBuilder();
        int[] packetNodeChildren = new int[children.size()];
        for (int i = 0, appendIndex = 0; i < children.size(); i++) {
            final int[] append = append(manager, children.get(i), to, redirects, id, redirect, player, argToPacketId);
            if (append.length > 0) {
                argToPacketId.put(children.get(i).argument(), append[0]);
            }
            if (append.length == 1) {
                packetNodeChildren[appendIndex++] = append[0];
            } else {
                packetNodeChildren = Arrays.copyOf(packetNodeChildren, packetNodeChildren.length + append.length - 1);
                System.arraycopy(append, 0, packetNodeChildren, appendIndex, append.length);
                appendIndex += append.length;
            }
        }
        node.children = packetNodeChildren;

        boolean isExecutable = graphNode.execution() != null && graphNode.execution().executor() != null;

        if (packetArgument instanceof ArgumentLiteral literal) {
            if (literal.getId().isEmpty()) {
                node.flags = DeclareCommandsPacket.TYPE_ROOT;
            } else {
                node.flags = literal(isExecutable, false);
                node.name = argument.getId();
                if (redirect != null) {
                    node.flags |= DeclareCommandsPacket.HAS_REDIRECT;
                    redirects.add((_, _) -> node.redirectedNode = redirect.get());
                }
            }
            to.add(node);
            return new int[]{id.getAndIncrement()};
        } else {
            if (packetArgument instanceof ArgumentCommand argCmd) {
                node.flags = literal(isExecutable, true);
                node.name = argument.getId();
                final String shortcut = argCmd.getShortcut();
                if (shortcut.isEmpty()) {
                    redirects.add((_, root) -> node.redirectedNode = root);
                } else {
                    redirects.add((graph, _) -> {
                        var sender = player == null ? manager.getConsoleSender() : player;
                        final List<Argument<?>> args = CommandParser.parser().parse(sender, graph, shortcut).args();
                        final Argument<?> last = args.getLast();
                        if (last.allowSpace()) {
                            node.redirectedNode = argToPacketId.get(args.get(args.size() - 2));
                        } else {
                            node.redirectedNode = argToPacketId.get(last);
                        }
                    });
                }
                to.add(node);

                return new int[]{id.getAndIncrement()};
            } else if (packetArgument instanceof ArgumentEnum<?> || (packetArgument instanceof ArgumentWord word && word.hasRestrictions())) {
                final List<String> entries = packetArgument instanceof ArgumentEnum<?> argumentEnum ?
                        argumentEnum.entries() :
                        Arrays.stream(((ArgumentWord) packetArgument).getRestrictions()).toList();
                final int[] res = new int[entries.size()];
                for (int i = 0; i < res.length; i++) {
                    String entry = entries.get(i);
                    final NodeBuilder subNode = new NodeBuilder();
                    subNode.children = node.children;
                    subNode.flags = literal(isExecutable, false);
                    subNode.name = entry;
                    if (redirect != null) {
                        subNode.flags |= DeclareCommandsPacket.HAS_REDIRECT;
                        redirects.add((_, _) -> subNode.redirectedNode = redirect.get());
                    }
                    to.add(subNode);
                    res[i] = id.getAndIncrement();
                }
                return res;
            } else if (packetArgument instanceof ArgumentGroup special) {
                List<Argument<?>> entries = special.group();
                int[] res = null;
                int[] last = new int[0];
                for (int i = 0; i < entries.size(); i++) {
                    Argument<?> entry = entries.get(i);
                    if (i == entries.size() - 1) {
                        // Last will be the parent of next args
                        final int[] l = append(manager, new GraphImpl.NodeImpl(entry, null, List.of()), to, redirects,
                                id, redirect, player, argToPacketId);
                        for (int n : l) {
                            to.get(n).children = node.children;
                        }
                        for (int n : last) {
                            to.get(n).children = l;
                        }
                        return res == null ? l : res;
                    } else if (i == 0) {
                        // First will be the children & parent of following
                        res = append(manager, new GraphImpl.NodeImpl(entry, null, List.of()), to, redirects, id,
                                null, player, argToPacketId);
                        last = res;
                    } else {
                        final int[] l = append(manager, new GraphImpl.NodeImpl(entry, null, List.of()), to, redirects,
                                id, null, player, argToPacketId);
                        for (int n : last) {
                            to.get(n).children = l;
                        }
                        last = l;
                    }
                }
                throw new RuntimeException("Arg group must have child args.");
            } else if (packetArgument instanceof ArgumentLoop<?> special) {
                AtomicInteger r = new AtomicInteger();
                int[] res = new int[special.arguments().size()];
                List<?> arguments = special.arguments();
                for (int i = 0, appendIndex = 0; i < arguments.size(); i++) {
                    Object arg = arguments.get(i);
                    final int[] append = append(manager, new GraphImpl.NodeImpl((Argument<?>) arg, null, List.of()), to,
                            redirects, id, r, player, argToPacketId);
                    if (append.length == 1) {
                        res[appendIndex++] = append[0];
                    } else {
                        res = Arrays.copyOf(res, res.length + append.length - 1);
                        System.arraycopy(append, 0, res, appendIndex, append.length);
                        appendIndex += append.length;
                    }
                }
                r.set(id.get());
                return res;
            } else {
                final boolean hasSuggestion = argument.hasSuggestion();
                node.flags = arg(isExecutable, hasSuggestion);
                node.name = argument.getId();
                node.parser = argument.parser();
                node.properties = argument.nodeProperties();
                if (redirect != null) {
                    node.flags |= DeclareCommandsPacket.HAS_REDIRECT;
                    redirects.add((_, _) -> node.redirectedNode = redirect.get());
                }
                if (hasSuggestion) {
                    node.suggestionsType = argument.suggestionType().getIdentifier();
                }
                to.add(node);
                return new int[]{id.getAndIncrement()};
            }
        }
    }

    private static byte literal(boolean executable, boolean hasRedirect) {
        byte flags = DeclareCommandsPacket.TYPE_LITERAL;
        if (executable) flags |= DeclareCommandsPacket.IS_EXECUTABLE;
        if (hasRedirect) flags |= DeclareCommandsPacket.HAS_REDIRECT;
        return flags;
    }

    private static byte arg(boolean executable, boolean hasSuggestion) {
        byte flags = DeclareCommandsPacket.TYPE_ARGUMENT;
        if (executable) flags |= DeclareCommandsPacket.IS_EXECUTABLE;
        if (hasSuggestion) flags |= DeclareCommandsPacket.HAS_SUGGESTION_TYPE;
        return flags;
    }

    private static final class NodeBuilder {
        byte flags;
        int[] children = new int[0];
        int redirectedNode;
        String name = "";
        @Nullable ArgumentParserType parser;
        byte @Nullable [] properties;
        String suggestionsType = "";

        DeclareCommandsPacket.Node build() {
            return new DeclareCommandsPacket.Node(flags, children, redirectedNode,
                    name, parser, properties,
                    suggestionsType);
        }
    }
}
