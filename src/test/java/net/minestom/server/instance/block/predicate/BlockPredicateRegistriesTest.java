package net.minestom.server.instance.block.predicate;

import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.component.DataComponents;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.SuspiciousGravelBlockHandler;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.item.enchant.EnchantmentTags;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryTranscoder;
import net.minestom.server.registry.TagKey;
import net.minestom.testing.RegistriesTest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RegistriesTest
public class BlockPredicateRegistriesTest {

    // See sibling files for blocks and properties tests

    @Nested
    class NbtPredicate {
        @Test
        public void testMatching(Registries registries) {
            var predicate = new BlockPredicate(CompoundBinaryTag.builder()
                    .putString("LootTable", "minecraft:test")
                    .build());
            var block = Block.SUSPICIOUS_GRAVEL
                    .withHandler(SuspiciousGravelBlockHandler.INSTANCE)
                    .withNbt(CompoundBinaryTag.builder()
                    .putString("LootTable", "minecraft:test")
                    .build());
            assertTrue(predicate.test(block, registries));
        }

        @Test
        public void testEmptyTarget(Registries registries) {
            var predicate = new BlockPredicate(CompoundBinaryTag.builder()
                    .putString("LootTable", "minecraft:test")
                    .build());
            var block = Block.SUSPICIOUS_GRAVEL
                    .withHandler(SuspiciousGravelBlockHandler.INSTANCE)
                    .withNbt(CompoundBinaryTag.builder()
                    .build());
            assertFalse(predicate.test(block, registries));
        }

        @Test
        public void testNoBlockEntity(Registries registries) {
            // Never match if the block has no client block entity

            var predicate = new BlockPredicate(CompoundBinaryTag.builder().build());
            var block = Block.STONE;
            assertFalse(predicate.test(block, registries), "stone should not match empty");
        }

        @Test
        public void testNoExposedTags(Registries registries) {
            var predicate = new BlockPredicate(CompoundBinaryTag.builder().putString("LootTable", "minecraft:stone").build());
            // No exposed tags because no block handler so cannot match
            assertFalse(predicate.test(Block.SUSPICIOUS_GRAVEL.withHandler(SuspiciousGravelBlockHandler.INSTANCE_NO_TAGS)
                    .withNbt(CompoundBinaryTag.builder().putString("LootTable", "minecraft:stone").build()), registries));

            // In this case its fine because when there is no block handler we send the entire block entity
            assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withNbt(CompoundBinaryTag.builder().putString("LootTable", "minecraft:stone").build()), registries));
        }
    }


    // Combinations

    @Test
    public void emptyMatchAnything(Registries registries) {
        var predicate = new BlockPredicate(null, null, null);
        assertTrue(predicate.test(Block.STONE_STAIRS, registries));
        assertTrue(predicate.test(Block.STONE_STAIRS.withProperty("facing", "east"), registries));
        assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withHandler(SuspiciousGravelBlockHandler.INSTANCE), registries));
        assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withNbt(CompoundBinaryTag.builder().build()), registries));
        assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withNbt(CompoundBinaryTag.builder().putString("LootTable", "minecraft:test").build()), registries));
        assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withHandler(SuspiciousGravelBlockHandler.INSTANCE)
                .withNbt(CompoundBinaryTag.builder().putString("LootTable", "minecraft:test").build()), registries));
    }

    @Test
    public void blockAlone(Registries registries) {
        var predicate = new BlockPredicate(Block.STONE);
        assertTrue(predicate.test(Block.STONE, registries));
        assertFalse(predicate.test(Block.DIRT, registries));
    }

    @Test
    public void componentPredicateUsesGivenRegistries(Registries registries) {
        final TagKey<Enchantment> damage = EnchantmentTags.EXCLUSIVE_SET_DAMAGE;
        // Only the vanilla enchantment registry defines the tag
        record Untagged(Registries registries, DynamicRegistry<Enchantment> enchantment) implements Registries.Delegating {
        }
        final Registries untagged = new Untagged(registries, DynamicRegistry.fromMap(registries.enchantment().key(),
                Map.entry(Enchantment.SHARPNESS.key(), Objects.requireNonNull(registries.enchantment().get(Enchantment.SHARPNESS)))));
        final DataComponentMap components = DataComponentMap.builder()
                .set(DataComponents.ENCHANTMENTS, new EnchantmentList(Enchantment.SHARPNESS, 1))
                .build();
        final BinaryTag componentsTag = DataComponent.MAP_NBT_TYPE
                .encode(new RegistryTranscoder<>(Transcoder.NBT, registries), components).orElseThrow();
        final Block block = Block.CHEST.withNbt(CompoundBinaryTag.builder().put("components", componentsTag).build());
        final BlockPredicate predicate = new BlockPredicate(new ComponentPredicateSet(List.of(
                new DataComponentPredicate.Enchantments(List.of(
                        new DataComponentPredicate.EnchantmentListPredicate(damage, null))))));

        assertTrue(predicate.test(block, registries));
        assertFalse(predicate.test(block, untagged));
    }

    @Test
    public void propsAlone(Registries registries) {
        var predicate = new BlockPredicate(PropertiesPredicate.exact("facing", "east"));
        assertTrue(predicate.test(Block.STONE_STAIRS.withProperty("facing", "east"), registries));
        assertTrue(predicate.test(Block.FURNACE.withProperty("facing", "east"), registries));
        assertFalse(predicate.test(Block.FURNACE, registries));
    }

    @Test
    public void nbtAlone(Registries registries) {
        var predicate = new BlockPredicate(CompoundBinaryTag.builder().putString("LootTable", "minecraft:stone").build());
        assertTrue(predicate.test(Block.SUSPICIOUS_GRAVEL.withHandler(SuspiciousGravelBlockHandler.INSTANCE)
                .withNbt(CompoundBinaryTag.builder().putString("LootTable", "minecraft:stone").build()), registries));
    }
}
