package net.minestom.server.registry;

import net.minestom.server.codec.Codec;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.Either;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/// A reference to a registry value, either a [RegistryKey] or a direct value. Only entry types that implement [Direct]
/// can be used as direct values.
///
/// @param <T> the registry entry type
public sealed interface Holder<T> permits RegistryKey, Holder.Direct {

    /// Creates a network type for holders. A registry key is written as its numeric ID in the selected registry, and a
    /// direct value with `registryNetworkType`. The buffer must hold a [Registries] context.
    ///
    /// @param selector            the selector that picks the registry from the context
    /// @param registryNetworkType the network type that writes and reads direct values
    /// @param <T>                 the registry entry type
    /// @return the holder network type
    static <T extends Holder<T>> NetworkBuffer.Type<Holder<T>> networkType(Registries.Selector<T> selector, NetworkBuffer.Type<T> registryNetworkType) {
        return new RegistryNetworkTypes.HolderNetworkTypeImpl<>(selector, registryNetworkType);
    }

    /// Creates a codec for holders. A registry key requires a [RegistryTranscoder] and is checked against the selected
    /// registry. A direct value uses `registryCodec` and needs no registry context.
    ///
    /// @param selector      the selector that picks the registry from the context
    /// @param registryCodec the codec that encodes and decodes direct values
    /// @param <T>           the registry entry type
    /// @return the holder codec
    static <T extends Holder<T>> Codec<Holder<T>> codec(Registries.Selector<T> selector, Codec<T> registryCodec) {
        return new RegistryCodecs.HolderCodec<>(selector, registryCodec);
    }

    /// Returns whether this holder is a direct value.
    ///
    /// @return `true` for a direct value, or `false` for a registry key
    default boolean isDirect() {
        return !(this instanceof RegistryKey<T>);
    }

    /// Returns this holder as a registry key.
    ///
    /// @return the registry key, or `null` for a direct value
    default @Nullable RegistryKey<T> asKey() {
        return this instanceof RegistryKey<T> key ? key : null;
    }

    /// Returns this holder as a direct value.
    ///
    /// @return the direct value, or `null` for a registry key
    default @Nullable T asValue() {
        return this instanceof RegistryKey<T> ? null : directValue();
    }

    /// Returns the registry key or the direct value of this holder.
    ///
    /// @return a left value holding the registry key, or a right value holding the direct value
    default Either<RegistryKey<T>, T> unwrap() {
        return this instanceof RegistryKey<T> key ? Either.left(key) : Either.right(directValue());
    }

    /// Resolves this holder in a registry. A direct value is returned as it is.
    ///
    /// @param registry the registry to look a registry key up in
    /// @return the value, or `null` when the registry key is not registered
    default @Nullable T resolve(Registry<T> registry) {
        return this instanceof RegistryKey<T> key ? registry.get(key) : directValue();
    }

    // Only Direct implements Holder besides RegistryKey, and a direct value is its own entry type
    @SuppressWarnings("unchecked")
    private T directValue() {
        return (T) this;
    }

    /// An entry type whose values can be used directly as holders, without a registry key.
    ///
    /// @param <T> the registry entry type
    @ApiStatus.NonExtendable
    non-sealed interface Direct<T extends Holder.Direct<T>> extends Holder<T> {
    }
}
