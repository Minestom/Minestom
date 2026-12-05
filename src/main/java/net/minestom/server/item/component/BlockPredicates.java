package net.minestom.server.item.component;

import net.minestom.server.codec.Codec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.predicate.BlockPredicate;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.registry.Registries;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * A list of block predicates used by adventure mode item components.
 * <p>
 * A block matches when any predicate matches. An empty list never matches. Block tags resolve against the registry
 * context passed to {@link #test(Block, Registries)}.
 *
 * @param predicates the predicates to test in order
 */
public record BlockPredicates(List<BlockPredicate> predicates) implements BiPredicate<Block, Registries> {
    /**
     * Will never match any block.
     */
    public static final BlockPredicates NEVER = new BlockPredicates(List.of());

    public static final NetworkBuffer.Type<BlockPredicates> NETWORK_TYPE = BlockPredicate.NETWORK_TYPE.list(Short.MAX_VALUE)
            .transform(BlockPredicates::new, BlockPredicates::predicates);
    public static final Codec<BlockPredicates> CODEC = BlockPredicate.CODEC.listOrSingle(Short.MAX_VALUE)
            .transform(BlockPredicates::new, BlockPredicates::predicates);

    public BlockPredicates {
        predicates = List.copyOf(predicates);
    }

    public BlockPredicates(BlockPredicate predicate) {
        this(List.of(predicate));
    }

    /**
     * Tests a block. Block tags and components resolve against {@code registries}.
     *
     * @param block      the block to test
     * @param registries the registry context of the block
     * @return whether any predicate matches
     */
    @Override
    public boolean test(Block block, Registries registries) {
        for (BlockPredicate predicate : predicates) {
            if (predicate.test(block, registries)) {
                return true;
            }
        }
        return false;
    }
}
