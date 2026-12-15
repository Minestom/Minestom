package net.minestom.server.registry;

import net.kyori.adventure.key.Key;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockKeys;
import net.minestom.server.instance.block.BlockTags;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RegistryTagsTest {

    @Test
    void getTagReturnsMembers() {
        final Registry<Block> blocks = Block.staticRegistry();
        final RegistryTag<Block> tag = blocks.getTag(BlockTags.MINEABLE_PICKAXE);
        assertNotNull(tag);
        assertEquals(BlockTags.MINEABLE_PICKAXE, tag.key());
        assertTrue(tag.contains(BlockKeys.STONE));
        assertFalse(tag.contains(BlockKeys.DIRT));
        assertSame(tag, blocks.getTag(BlockTags.MINEABLE_PICKAXE.key()));
        assertTrue(blocks.tags().contains(tag));
        assertTrue(BlockTags.MINEABLE_PICKAXE.contains(blocks, BlockKeys.STONE));
        assertFalse(BlockTags.MINEABLE_PICKAXE.contains(blocks, BlockKeys.DIRT));

        final TagKey<Block> undefined = TagKey.of("minestom:undefined");
        assertNull(blocks.getTag(undefined));
        assertFalse(undefined.contains(blocks, BlockKeys.STONE));
    }

    @Test
    void staticValuesMatchTheirKeys() {
        final RegistryTag<Block> logs = Block.staticRegistry().getTag(BlockTags.LOGS);
        assertNotNull(logs);
        assertTrue(logs.contains(Block.OAK_LOG));
        assertTrue(logs.contains(Block.OAK_LOG.withProperty("axis", "x")));
        assertFalse(logs.contains(Block.STONE));
    }

    @Test
    void getOrCreateTagDefinesEmptyTag() {
        final DynamicRegistry<String> registry = registry(Map.of());
        final TagKey<String> tag = TagKey.of("minestom:created");
        assertNull(registry.getTag(tag));

        final RegistryTag<String> created = registry.getOrCreateTag(tag);
        assertEquals(tag, created.key());
        assertEquals(0, created.size());
        assertSame(created, registry.getTag(tag));
        assertTrue(registry.tags().contains(created));

        assertTrue(registry.removeTag(tag));
        assertNull(registry.getTag(tag));
        assertFalse(registry.tags().contains(created));
    }

    @Test
    void removingEntryRemovesItFromTags() {
        final RegistryKey<String> first = RegistryKey.of("minestom:first");
        final RegistryKey<String> second = RegistryKey.of("minestom:second");
        final TagKey<String> tag = TagKey.of("minestom:both");
        final DynamicRegistry<String> registry = registry(Map.of(tag, Set.of(first, second)));
        registry.register(first.key(), "first");
        registry.register(second.key(), "second");

        assertTrue(registry.remove(first.key()));
        final RegistryTag<String> remaining = registry.getTag(tag);
        assertNotNull(remaining);
        assertEquals(1, remaining.size());
        assertTrue(remaining.contains(second));
        assertFalse(tag.contains(registry, first));
        assertTrue(tag.contains(registry, second));
    }

    // Registries only define tags with members while loading, so the test registry receives its tags up front.
    private static DynamicRegistry<String> registry(Map<TagKey<String>, Set<RegistryKey<String>>> tags) {
        final Map<TagKey<String>, RegistryTag<String>> registryTags = new ConcurrentHashMap<>();
        tags.forEach((key, members) -> registryTags.put(key, new RegistryTagImpl<>(key, members)));
        return new DynamicRegistryImpl<>(Key.key("minestom:strings"), null,
                new ArrayList<>(), new HashMap<>(), new ArrayList<>(),
                new HashMap<>(), new HashMap<>(), new ArrayList<>(),
                registryTags);
    }
}
