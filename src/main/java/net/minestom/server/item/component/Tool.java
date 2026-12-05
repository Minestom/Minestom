package net.minestom.server.item.component;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.registry.HolderSet;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.Registry;
import net.minestom.server.registry.RegistryKey;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public record Tool(List<Rule> rules, float defaultMiningSpeed, int damagePerBlock,
                   boolean canDestroyBlocksInCreative) {
    public static final float DEFAULT_MINING_SPEED = 1.0f;
    public static final int DEFAULT_DAMAGE_PER_BLOCK = 1;

    public static final NetworkBuffer.Type<Tool> NETWORK_TYPE = NetworkBufferTemplate.template(
            Rule.NETWORK_TYPE.list(Short.MAX_VALUE), Tool::rules,
            NetworkBuffer.FLOAT, Tool::defaultMiningSpeed,
            NetworkBuffer.VAR_INT, Tool::damagePerBlock,
            NetworkBuffer.BOOLEAN, Tool::canDestroyBlocksInCreative,
            Tool::new);
    public static final Codec<Tool> CODEC = StructCodec.struct(
            "rules", Rule.CODEC.list(), Tool::rules,
            "default_mining_speed", Codec.FLOAT.optional(DEFAULT_MINING_SPEED), Tool::defaultMiningSpeed,
            "damage_per_block", Codec.INT.optional(DEFAULT_DAMAGE_PER_BLOCK), Tool::damagePerBlock,
            "can_destroy_blocks_in_creative", Codec.BOOLEAN.optional(true), Tool::canDestroyBlocksInCreative,
            Tool::new);

    public Tool {
        rules = List.copyOf(rules);
    }

    public record Rule(HolderSet<Block> blocks, @Nullable Float speed, @Nullable Boolean correctForDrops) {

        public static final NetworkBuffer.Type<Rule> NETWORK_TYPE = NetworkBufferTemplate.template(
                HolderSet.networkType(Registries::blocks), Rule::blocks,
                NetworkBuffer.FLOAT.optional(), Rule::speed,
                NetworkBuffer.BOOLEAN.optional(), Rule::correctForDrops,
                Rule::new
        );
        public static final Codec<Rule> CODEC = StructCodec.struct(
                "blocks", HolderSet.codec(Registries::blocks), Rule::blocks,
                "speed", Codec.FLOAT.optional(), Rule::speed,
                "correct_for_drops", Codec.BOOLEAN.optional(), Rule::correctForDrops,
                Rule::new);
    }

    /**
     * Returns whether this tool is correct for drops from the given block key.
     *
     * @param block  the block key to test
     * @param blocks the block registry used to resolve tag rules
     * @return the {@code correct_for_drops} value of the first matching rule that sets it, or {@code false}
     *         if none does
     */
    public boolean isCorrectForDrops(RegistryKey<Block> block, Registry<Block> blocks) {
        for (Rule rule : rules) {
            if (rule.correctForDrops != null && rule.blocks.contains(blocks, block)) {
                // First matching rule is picked, other rules are ignored
                return rule.correctForDrops;
            }
        }
        return false;
    }

    /**
     * Returns this tool's mining speed for the given block key.
     *
     * @param block  the block key to test
     * @param blocks the block registry used to resolve tag rules
     * @return the speed of the first matching rule that sets one, or {@link #defaultMiningSpeed()} if none does
     */
    public float getSpeed(RegistryKey<Block> block, Registry<Block> blocks) {
        for (Rule rule : rules) {
            if (rule.speed != null && rule.blocks.contains(blocks, block)) {
                // First matching rule is picked, other rules are ignored
                return rule.speed;
            }
        }
        return defaultMiningSpeed;
    }
}
