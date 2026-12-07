package net.minestom.server.instance.block.predicate;

import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.Result;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockHandler;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.registry.HolderSet;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryTranscoder;
import net.minestom.server.utils.block.BlockUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;

/**
 * Tests a block's type, state, NBT, and components. A predicate with no filters matches every block.
 * <p>
 * NBT matching only checks data returned by {@link BlockHandler#getBlockEntityTags()}, which is the data sent to clients.
 * Component matching decodes the block's serialized components. Block tags and components resolve against the registry
 * context passed to {@link #test(Block, Registries)}, usually the context of the block's instance.
 *
 * @param blocks the block keys or tags to match
 * @param state the block properties to match
 * @param nbt the block NBT to match
 * @param components the block components to match
 */
public record BlockPredicate(
        @Nullable HolderSet<Block> blocks,
        @Nullable PropertiesPredicate state,
        @Nullable NbtPredicate nbt,
        DataComponentPredicates components
) implements BiPredicate<Block, Registries> {
    /**
     * Matches all blocks.
     */
    public static final BlockPredicate ALL = new BlockPredicate(null, null, null, DataComponentPredicates.EMPTY);
    /**
     * <p>Matches no blocks.</p>
     *
     * <p>Works based on the property that an exact property will never match a property which doesn't exist on any block.</p>
     */
    public static final BlockPredicate NONE = new BlockPredicate(null, new PropertiesPredicate(Map.of("no_such_property", new PropertiesPredicate.ValuePredicate.Exact("never"))), null, DataComponentPredicates.EMPTY);

    public static final NetworkBuffer.Type<BlockPredicate> NETWORK_TYPE = NetworkBufferTemplate.template(
            HolderSet.networkType(Registries::blocks).optional(), BlockPredicate::blocks,
            PropertiesPredicate.NETWORK_TYPE.optional(), BlockPredicate::state,
            NbtPredicate.NETWORK_TYPE.optional(), BlockPredicate::nbt,
            DataComponentPredicates.NETWORK_TYPE, BlockPredicate::components,
            BlockPredicate::new
    );

    public static final Codec<BlockPredicate> CODEC = StructCodec.struct(
            "blocks", HolderSet.codec(Registries::blocks).optional(), BlockPredicate::blocks,
            "state", PropertiesPredicate.CODEC.optional(), BlockPredicate::state,
            "nbt", NbtPredicate.CODEC.optional(), BlockPredicate::nbt,
            StructCodec.INLINE, DataComponentPredicates.CODEC, BlockPredicate::components,
            BlockPredicate::new
    );

    public BlockPredicate(HolderSet<Block> blocks) {
        this(blocks, null, null, DataComponentPredicates.EMPTY);
    }

    public BlockPredicate(Block... blocks) {
        this(HolderSet.direct(Arrays.stream(blocks).map(Block::registryKey).toList()));
    }

    public BlockPredicate(PropertiesPredicate state) {
        this(null, state, null, DataComponentPredicates.EMPTY);
    }

    public BlockPredicate(CompoundBinaryTag nbt) {
        this(new NbtPredicate(nbt));
    }

    public BlockPredicate(NbtPredicate nbt) {
        this(null, null, nbt, DataComponentPredicates.EMPTY);
    }

    public BlockPredicate(DataComponentMap components) {
        this(null, null, null, new DataComponentPredicates(components, ComponentPredicateSet.EMPTY));
    }

    public BlockPredicate(ComponentPredicateSet predicates) {
        this(null, null, null, new DataComponentPredicates(DataComponentMap.EMPTY, predicates));
    }

    public BlockPredicate(DataComponentPredicates predicates) {
        this(null, null, null, predicates);
    }

    public BlockPredicate(@Nullable HolderSet<Block> blocks, @Nullable PropertiesPredicate state, @Nullable NbtPredicate nbt) {
        this(blocks, state, nbt, DataComponentPredicates.EMPTY);
    }

    public BlockPredicate {
        Objects.requireNonNull(components, "Component predicates cannot be null");
    }

    /**
     * Tests a block. Block tags and components resolve against {@code registries}.
     *
     * @param block      the block to test
     * @param registries the registry context of the block
     * @return whether the block matches
     */
    @Override
    public boolean test(Block block, Registries registries) {
        if (blocks != null && !blocks.contains(registries.blocks(), block.registryKey()))
            return false;
        if (state != null && !state.test(block))
            return false;
        if (nbt != null && (block.nbt() == null || !nbt.test(BlockUtils.extractClientNbt(block))))
            return false;
        if (components.exact().isEmpty() && components.predicates().isEmpty())
            return true;
        if (block.nbt() == null)
            return false; // If a block has no NBT (it's not a block entity), any component predicates must return false

        CompoundBinaryTag componentsTag = block.nbt().getCompound("components");
        final Transcoder<BinaryTag> coder = new RegistryTranscoder<>(Transcoder.NBT, registries);
        final var componentMapResult = DataComponent.MAP_NBT_TYPE.decode(coder, componentsTag);
        return componentMapResult instanceof Result.Ok(DataComponentMap componentMap)
                && components.test(componentMap, registries);
    }
}
