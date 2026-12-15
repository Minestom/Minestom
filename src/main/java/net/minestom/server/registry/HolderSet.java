package net.minestom.server.registry;

import net.minestom.server.codec.Codec;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.Either;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/// A set of registry entries, either a [TagKey] or a direct list of holders. Like a [Holder], it is resolved in a
/// registry when used. A tag key takes its members from the registry, and a direct set holds its own.
///
/// Despite the name, a direct holder set is an ordered list. It keeps encounter order, allows duplicates, and may mix
/// registry keys with direct values.
///
/// ```java
/// HolderSet<Block> buildingBlocks = HolderSet.direct(BlockKeys.STONE, BlockKeys.GLASS);
/// boolean containsStone = buildingBlocks.contains(registries.blocks(), BlockKeys.STONE);
/// boolean isMineable = BlockTags.MINEABLE_PICKAXE.contains(registries.blocks(), BlockKeys.STONE);
/// ```
///
/// @param <T> the registry entry type
public sealed interface HolderSet<T> permits TagKey, HolderSetImpl {
    /// Creates a codec for tag references and direct lists of registry keys. A tag reference is a string that starts
    /// with `#`, and a direct set is one key or a list of keys. Without a [RegistryTranscoder], keys and tags are
    /// encoded and decoded without being checked. With one, keys must be registered and tags must exist in the selected
    /// registry, both when encoding and when decoding.
    ///
    /// @param selector the selector that picks the registry from the context
    /// @param <T>      the registry entry type
    /// @return the holder set codec
    static <T> Codec<HolderSet<T>> codec(Registries.Selector<T> selector) {
        return new RegistryCodecs.HolderSetCodec<>(selector, null);
    }

    /// Creates a codec for tag references and direct lists of holders. Direct entries may be registry keys or direct
    /// values encoded with `registryCodec`. Otherwise it behaves like [#codec(Registries.Selector)].
    ///
    /// @param selector      the selector that picks the registry from the context
    /// @param registryCodec the codec that encodes and decodes direct values
    /// @param <T>           the registry entry type
    /// @return the holder set codec
    static <T extends Holder<T>> Codec<HolderSet<T>> codec(Registries.Selector<T> selector, Codec<T> registryCodec) {
        return new RegistryCodecs.HolderSetCodec<>(selector, registryCodec);
    }

    /// Creates a network type for tag references and direct sets of registry keys. A tag reference is written by name
    /// and must exist in the selected registry, and direct keys are written by their numeric IDs, which must exist in
    /// the buffer's registry context. Writing or reading anything but an empty direct set needs a [Registries] context
    /// in the buffer. Direct values cannot be written and fail with [IllegalStateException].
    ///
    /// @param selector the selector that picks the registry from the context
    /// @param <T>      the registry entry type
    /// @return the holder set network type
    static <T> NetworkBuffer.Type<HolderSet<T>> networkType(Registries.Selector<T> selector) {
        return new RegistryNetworkTypes.HolderSetNetworkType<>(selector);
    }

    /// Returns an empty direct holder set.
    ///
    /// @param <T> the registry entry type
    /// @return the empty holder set
    static <T> HolderSet<T> empty() {
        return HolderSetImpl.empty();
    }

    /// Creates a direct holder set with a copy of `holders`.
    ///
    /// @param holders the holders
    /// @param <T>     the registry entry type
    /// @return the direct holder set
    static <T> HolderSet<T> direct(Collection<? extends Holder<T>> holders) {
        return HolderSetImpl.of(holders);
    }

    /// Creates a direct holder set with a copy of `holders`.
    ///
    /// @param holders the holders
    /// @param <T>     the registry entry type
    /// @return the direct holder set
    @SafeVarargs
    @SuppressWarnings("varargs")
    static <T> HolderSet<T> direct(Holder<T>... holders) {
        return HolderSetImpl.of(Arrays.asList(holders));
    }

    /// Returns the members of this set in a registry. A direct set returns its holders in encounter order without
    /// consulting the registry, so it never returns `null`. A tag key returns the [RegistryTag] that the registry
    /// defines for it, whose members come in no particular order, or `null` when the registry does not define the tag.
    ///
    /// @param registry the registry used to resolve a tag key
    /// @return the members, or `null` for a tag key that the registry does not define
    @Nullable Iterable<? extends Holder<T>> resolve(Registry<T> registry);

    /// Returns whether `holder` is a member of this set in `registry`. A direct set contains the holders equal to one
    /// it lists, without consulting the registry. A tag key contains the registry keys that the registry lists in the
    /// tag, and never a direct value. Registry keys match by their key, so a static registry value such as a block
    /// matches its registry key.
    ///
    /// @param registry the registry used to resolve a tag key
    /// @param holder   the registry key or direct value
    /// @return `true` when the holder is a member
    boolean contains(Registry<T> registry, Holder<T> holder);

    /// Returns the tag key or the direct holders of this set.
    ///
    /// @return a left value holding the tag key, or a right value holding the direct holders
    default Either<TagKey<T>, @Unmodifiable List<Holder<T>>> unwrap() {
        return switch (this) {
            case TagKey<T> tag -> Either.left(tag);
            case HolderSetImpl<T> direct -> Either.right(direct.values());
        };
    }
}
