package net.minestom.server.item.component;

import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponents;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockKeys;
import net.minestom.server.instance.block.BlockTags;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.HolderSet;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.Registry;
import net.minestom.server.registry.TagKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolTest extends AbstractItemComponentRegistriesTest<Tool> {

    @Override
    protected DataComponent<Tool> component() {
        return DataComponents.TOOL;
    }

    @Override
    protected List<Map.Entry<String, Tool>> directReadWriteEntries() {
        return List.of(
                Map.entry("no rules", new Tool(List.of(),
                        Tool.DEFAULT_MINING_SPEED, Tool.DEFAULT_DAMAGE_PER_BLOCK, true)),
                Map.entry("direct blocks", new Tool(
                        List.of(new Tool.Rule(HolderSet.direct(BlockKeys.STONE, BlockKeys.DIRT), 4f, true)),
                        2f, 2, false)),
                Map.entry("tag", new Tool(
                        List.of(new Tool.Rule(TagKey.of("minecraft:mineable/pickaxe"), 8f, null)),
                        Tool.DEFAULT_MINING_SPEED, Tool.DEFAULT_DAMAGE_PER_BLOCK, true))
        );
    }

    @Test
    void resolvesTagRulesInGivenRegistry(Registries registries) {
        final Tool tool = new Tool(List.of(new Tool.Rule(BlockTags.MINEABLE_PICKAXE, 2f, true)), 1f, 1, true);

        final Registry<Block> tagged = registries.blocks();
        assertTrue(tool.isCorrectForDrops(BlockKeys.STONE, tagged));
        assertEquals(2f, tool.getSpeed(BlockKeys.STONE, tagged));

        final Registry<Block> untagged = DynamicRegistry.fromMap(tagged.key(), Map.entry(Block.STONE.key(), Block.STONE));
        assertFalse(tool.isCorrectForDrops(BlockKeys.STONE, untagged));
        assertEquals(1f, tool.getSpeed(BlockKeys.STONE, untagged));
    }
}
