package net.minestom.server.registry;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.Result;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponents;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockKeys;
import net.minestom.server.instance.block.BlockTags;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.Either;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class RegistryCodecTest {
    private record Fake(String name) implements Holder.Direct<Fake> {
    }

    private static final RegistryKey<Registry<Fake>> FAKE_REGISTRY = RegistryKey.of("minestom:fake");
    private static final Registries.Selector<Fake> FAKE_SELECTOR = registries -> ((FakeContext) registries).fake();
    private static final Registries DEFAULT = Registries.vanilla();
    private static final Codec<Fake> FAKE_CODEC = StructCodec.struct(
            "name", Codec.STRING, Fake::name,
            Fake::new);

    @Test
    void directValuesNeedNoRegistryContext() {
        final Fake expected = new Fake("inline");
        final Codec<HolderSet<Fake>> setCodec = HolderSet.codec(FAKE_SELECTOR, FAKE_CODEC);
        final var encodedSet = setCodec.encode(Transcoder.JSON, HolderSet.direct(expected)).orElseThrow();
        assertEquals(List.of(expected), holders(setCodec.decode(Transcoder.JSON, encodedSet).orElseThrow()));
    }

    @Test
    void holderSetSupportsCompactInlineValue() {
        final Registry<Fake> registry = fakeRegistry(Map.of());
        final Codec<HolderSet<Fake>> codec = HolderSet.codec(FAKE_SELECTOR, FAKE_CODEC);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);
        final Fake expected = new Fake("inline");

        final HolderSet<Fake> decoded = codec.decode(
                transcoder, JsonParser.parseString("{\"name\":\"inline\"}")).orElseThrow();
        assertEquals(List.of(expected), holders(decoded));
        assertEquals(JsonParser.parseString("{\"name\":\"inline\"}"), codec.encode(transcoder, decoded).orElseThrow());
    }

    @Test
    void holderSetPreservesReferenceOrderAndDuplicates() {
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of());
        final RegistryKey<Fake> first = registry.register("minestom:first", new Fake("first"));
        final RegistryKey<Fake> second = registry.register("minestom:second", new Fake("second"));
        final Codec<HolderSet<Fake>> codec = HolderSet.codec(FAKE_SELECTOR, FAKE_CODEC);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);

        final HolderSet<Fake> decoded = codec.decode(
                transcoder, JsonParser.parseString("[\"minestom:first\",\"minestom:first\",\"minestom:second\"]"))
                .orElseThrow();
        assertEquals(List.of(first, first, second), holders(decoded));
    }

    @Test
    void holderSetSupportsMixedKinds() {
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of());
        final RegistryKey<Fake> reference = registry.register("minestom:reference", new Fake("registered"));
        final Codec<HolderSet<Fake>> codec = HolderSet.codec(FAKE_SELECTOR, FAKE_CODEC);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);
        final HolderSet<Fake> mixed = HolderSet.direct(new Fake("inline"), reference);

        final var encoded = codec.encode(transcoder, mixed).orElseThrow();
        assertEquals(JsonParser.parseString("[{\"name\":\"inline\"},\"minestom:reference\"]"), encoded);
        assertEquals(holders(mixed), holders(codec.decode(transcoder, encoded).orElseThrow()));
    }

    @Test
    void holderSetMembershipMatchesHoldersByEquality() {
        final RegistryKey<Fake> reference = RegistryKey.of("minestom:reference");
        final TagKey<Fake> tag = TagKey.of("minestom:tagged");
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of(tag, Set.of(reference)));
        final Fake registered = new Fake("registered");
        registry.register(reference.key(), registered);
        final Fake inline = new Fake("inline");
        final HolderSet<Fake> direct = HolderSet.direct(inline, reference);

        assertTrue(direct.contains(registry, reference));
        assertTrue(direct.contains(registry, new Fake("inline")));
        // The inline value equal to the registered one is not the same holder as its key.
        assertFalse(direct.contains(registry, registered));
        assertFalse(direct.contains(registry, RegistryKey.of("minestom:other")));

        assertTrue(tag.contains(registry, reference));
        assertFalse(tag.contains(registry, registered));
        assertFalse(tag.contains(registry, inline));
        assertFalse(TagKey.<Fake>of("minestom:missing").contains(registry, reference));
    }

    @Test
    void staticValuesMatchTheirRegistryKeys() {
        final Registry<Block> blocks = DEFAULT.blocks();

        assertEquals(HolderSet.direct(BlockKeys.STONE), HolderSet.direct(Block.STONE.registryKey()));
        assertTrue(HolderSet.direct(BlockKeys.STONE).contains(blocks, Block.STONE));
        assertTrue(HolderSet.direct(Block.STONE.registryKey()).contains(blocks, BlockKeys.STONE));
        assertTrue(BlockTags.MINEABLE_PICKAXE.contains(blocks, Block.STONE));
        assertFalse(BlockTags.MINEABLE_PICKAXE.contains(blocks, Block.DIRT));
    }

    @Test
    void directSetsKeepOrderAndDuplicates() {
        final RegistryKey<Fake> first = RegistryKey.of("minestom:first");
        final RegistryKey<Fake> second = RegistryKey.of("minestom:second");

        assertNotEquals(HolderSet.direct(first, second), HolderSet.direct(second, first));
        assertNotEquals(HolderSet.direct(first), HolderSet.direct(first, first));
    }

    @Test
    void directReferenceValidatesAgainstRegistry() {
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of());
        registry.register("minestom:present", new Fake("present"));
        final Codec<HolderSet<Fake>> codec = HolderSet.codec(FAKE_SELECTOR);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);

        assertInstanceOf(Result.Error.class,
                codec.decode(transcoder, JsonParser.parseString("\"minestom:missing\"")));
        assertInstanceOf(Result.Error.class,
                codec.decode(transcoder, JsonParser.parseString("[\"minestom:missing\"]")));
    }

    @Test
    void tagReferenceEncodesAndDecodesAgainstRegistry() {
        final TagKey<Fake> tagKey = TagKey.of("minestom:test");
        final RegistryKey<Fake> key = RegistryKey.of("minestom:entry");
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of(tagKey, Set.of(key)));
        registry.register(key.key(), new Fake("entry"));
        final Registry<Fake> without = fakeRegistry(Map.of());

        final Codec<HolderSet<Fake>> codec = HolderSet.codec(FAKE_SELECTOR);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);
        final JsonElement encoded = codec.encode(transcoder, tagKey).orElseThrow();
        assertEquals(JsonParser.parseString("\"#minestom:test\""), encoded);
        assertEquals(tagKey, codec.decode(transcoder, encoded).orElseThrow());
        assertEquals(tagKey, codec.decode(Transcoder.JSON, encoded).orElseThrow());
        assertSame(registry.getTag(tagKey), tagKey.resolve(registry));
        assertNull(tagKey.resolve(without));
        assertTrue(tagKey.contains(registry, key));
        assertFalse(tagKey.contains(without, key));

        final RegistryTranscoder<JsonElement> missing = transcoder(without);
        assertInstanceOf(Result.Error.class, codec.decode(missing, encoded));
        assertInstanceOf(Result.Error.class, codec.encode(missing, tagKey));
        // Without a registry context, the tag is not checked
        assertEquals(encoded, codec.encode(Transcoder.JSON, tagKey).orElseThrow());
    }

    @Test
    void tagKeyCodecValidatesBothWays() {
        final TagKey<Fake> tagKey = TagKey.of("minestom:test");
        final Registry<Fake> registry = fakeRegistry(Map.of(tagKey, Set.of()));
        final Registry<Fake> without = fakeRegistry(Map.of());
        final Codec<TagKey<Fake>> codec = TagKey.codec(FAKE_SELECTOR);
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);

        final JsonElement encoded = codec.encode(transcoder, tagKey).orElseThrow();
        assertEquals(JsonParser.parseString("\"minestom:test\""), encoded);
        assertEquals(tagKey, codec.decode(transcoder, encoded).orElseThrow());

        final RegistryTranscoder<JsonElement> missing = transcoder(without);
        assertInstanceOf(Result.Error.class, codec.decode(missing, encoded));
        assertInstanceOf(Result.Error.class, codec.encode(missing, tagKey));
    }

    @Test
    void tagReferenceNetworkTypeWritesNameAndValidatesBothWays() {
        final TagKey<Fake> tagKey = TagKey.of("minestom:test");
        final RegistryKey<Fake> key = RegistryKey.of("minestom:entry");
        final DynamicRegistry<Fake> registry = fakeRegistry(Map.of(tagKey, Set.of(key)));
        registry.register(key.key(), new Fake("entry"));

        final NetworkBuffer.Type<HolderSet<Fake>> type = HolderSet.networkType(FAKE_SELECTOR);
        final NetworkBuffer buffer = NetworkBuffer.resizableBuffer(fakeContext(registry));
        buffer.write(type, tagKey);
        assertEquals(0, buffer.read(NetworkBuffer.VAR_INT));
        assertEquals(tagKey.key(), buffer.read(NetworkBuffer.KEY));
        buffer.readIndex(0);
        assertEquals(tagKey, buffer.read(type));

        final Registry<Fake> without = fakeRegistry(Map.of());
        final NetworkBuffer missing = NetworkBuffer.resizableBuffer(fakeContext(without));
        assertThrows(IllegalStateException.class, () -> missing.write(type, tagKey));
        buffer.readIndex(0);
        buffer.registries(fakeContext(without));
        assertThrows(IllegalStateException.class, () -> buffer.read(type));

        final NetworkBuffer direct = NetworkBuffer.resizableBuffer(fakeContext(registry));
        direct.write(type, HolderSet.direct(key));
        assertEquals(List.of(key), direct.read(type).resolve(registry));
        assertThrows(IllegalStateException.class, () -> direct.write(type, HolderSet.direct(new Fake("inline"))));
    }

    @Test
    void tagCodecsReturnErrorsForMalformedKeys() {
        final Registry<Fake> registry = fakeRegistry(Map.of());
        final RegistryTranscoder<JsonElement> transcoder = transcoder(registry);
        final var malformed = JsonParser.parseString("\"invalid key\"");

        assertInstanceOf(Result.Error.class,
                assertDoesNotThrow(() -> TagKey.codec(FAKE_SELECTOR).decode(transcoder, malformed)));
        assertInstanceOf(Result.Error.class,
                assertDoesNotThrow(() -> HolderSet.codec(FAKE_SELECTOR).decode(transcoder, malformed)));
        assertInstanceOf(Result.Error.class,
                assertDoesNotThrow(() -> HolderSet.codec(FAKE_SELECTOR)
                        .decode(transcoder, JsonParser.parseString("\"#invalid key\""))));
        assertInstanceOf(Result.Error.class,
                assertDoesNotThrow(() -> HolderSet.codec(FAKE_SELECTOR)
                        .decode(transcoder, JsonParser.parseString("[\"invalid key\"]"))));
    }

    @Test
    void holderSetNetworkTypeRejectsImpossibleCountBeforeAllocation() {
        final NetworkBuffer buffer = NetworkBuffer.resizableBuffer(1, DEFAULT);
        buffer.write(NetworkBuffer.VAR_INT, Integer.MAX_VALUE);

        assertThrows(IllegalStateException.class, () -> DataComponents.REPAIRABLE.read(buffer));
    }

    @Test
    void emptyHolderSetNetworkTypeDoesNotRequireRegistries() {
        final NetworkBuffer.Type<HolderSet<Fake>> type = HolderSet.networkType(FAKE_SELECTOR);
        final NetworkBuffer buffer = NetworkBuffer.resizableBuffer();

        buffer.write(type, HolderSet.empty());

        assertEquals(1, buffer.writeIndex());
        assertEquals(HolderSet.empty(), buffer.read(type));
    }

    private static <T> List<Holder<T>> holders(HolderSet<T> holderSet) {
        return switch (holderSet.unwrap()) {
            case Either.Left(TagKey<T> tag) -> throw new AssertionError("Expected a direct holder set, got " + tag);
            case Either.Right(List<Holder<T>> values) -> values;
        };
    }

    // Registries only define tags with members while loading, so the test registry receives its tags up front.
    private static DynamicRegistry<Fake> fakeRegistry(Map<TagKey<Fake>, Set<RegistryKey<Fake>>> tags) {
        final Map<TagKey<Fake>, RegistryTag<Fake>> registryTags = new ConcurrentHashMap<>();
        tags.forEach((key, members) -> registryTags.put(key, new RegistryTagImpl<>(key, members)));
        return new DynamicRegistryImpl<>(FAKE_REGISTRY.key(), FAKE_CODEC,
                new ArrayList<>(), new HashMap<>(), new ArrayList<>(),
                new HashMap<>(), new HashMap<>(), new ArrayList<>(),
                registryTags);
    }

    private static RegistryTranscoder<JsonElement> transcoder(Registry<Fake> registry) {
        return new RegistryTranscoder<>(Transcoder.JSON, fakeContext(registry));
    }

    private static Registries fakeContext(Registry<Fake> registry) {
        return new FakeContext(DEFAULT, registry);
    }

    private record FakeContext(Registries registries, Registry<Fake> fake) implements Registries.Delegating {
    }
}
