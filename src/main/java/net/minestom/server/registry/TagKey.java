package net.minestom.server.registry;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.key.KeyPattern;
import net.kyori.adventure.key.Keyed;
import net.minestom.server.codec.Codec;
import net.minestom.server.network.NetworkBuffer;
import org.jetbrains.annotations.Nullable;

/// A typed name for a tag of a [Registry]. The key does not include the leading `#` of a textual tag reference, but the
/// string form does, for example `#minecraft:logs`. Look up the members with [Registry#getTag(TagKey)].
///
/// Like a [RegistryKey], a tag key holds no registry. A tag key is also a [HolderSet]. Entries store the tag key and
/// look up its members in the registry they are used with, so a changed tag applies to every entry that names it.
///
/// @param <T> the registry entry type
public sealed interface TagKey<T> extends HolderSet<T>, Keyed permits TagKeyImpl {
    /// Creates a codec that writes a tag key without its leading `#`. Encoding and decoding require a
    /// [RegistryTranscoder], and fail when the selected registry does not define the tag.
    ///
    /// @param selector the selector that picks the registry from the context
    /// @param <T>      the registry entry type
    /// @return the tag key codec
    static <T> Codec<TagKey<T>> codec(Registries.Selector<T> selector) {
        return new RegistryCodecs.TagKeyCodec<>(selector);
    }

    /// Creates a network type that writes a tag key as a namespaced string without its leading `#`. The selector is
    /// unused and only ties the type parameter to its registry.
    ///
    /// @param selector the selector that picks the registry from the context
    /// @param <T>      the registry entry type
    /// @return the tag key network type
    static <T> NetworkBuffer.Type<TagKey<T>> networkType(Registries.Selector<T> selector) {
        return NetworkBuffer.KEY.transform(TagKeyImpl::new, TagKey::key);
    }

    /// Creates a tag key from a textual tag reference.
    ///
    /// @param hashedKey a namespaced key that starts with `#`
    /// @param <T>       the registry entry type
    /// @return the tag key, without the leading `#`
    /// @throws IllegalArgumentException if `hashedKey` does not start with `#` or the rest is not a valid key
    static <T> TagKey<T> ofHash(String hashedKey) {
        if (!hashedKey.startsWith("#"))
            throw new IllegalArgumentException("Hashed key must start with '#': " + hashedKey);
        return of(hashedKey.substring(1));
    }

    /// Creates a tag key from a string without a leading `#`. Only the syntax is checked, not whether the tag exists.
    ///
    /// @param key the tag key without a leading `#`
    /// @param <T> the registry entry type
    /// @return the tag key
    /// @throws IllegalArgumentException if `key` is not a valid key
    static <T> TagKey<T> of(@KeyPattern String key) {
        return of(Key.key(key));
    }

    /// Creates a tag key without checking that the tag exists. See [#of(String)].
    ///
    /// @param key the tag key
    /// @param <T> the registry entry type
    /// @return the tag key
    static <T> TagKey<T> of(Key key) {
        return new TagKeyImpl<>(key);
    }

    /// Returns the members of this tag in `registry`, which is the same as calling [Registry#getTag(TagKey)].
    ///
    /// @param registry the registry that defines the tag
    /// @return the tag, or `null` when the registry does not define it
    @Override
    default @Nullable RegistryTag<T> resolve(Registry<T> registry) {
        return registry.getTag(this);
    }

    /// Returns whether `registry` defines this tag with `holder` as a member. Only registry keys can be members, so a
    /// direct value never is.
    ///
    /// @param registry the registry that defines the tag
    /// @param holder   the registry key or direct value
    /// @return `true` when the holder is a registry key listed in the tag
    @Override
    default boolean contains(Registry<T> registry, Holder<T> holder) {
        if (!(holder instanceof RegistryKey<T> key)) return false;
        final RegistryTag<T> tag = registry.getTag(this);
        return tag != null && tag.contains(key);
    }

    /// Returns the textual tag reference, which is the key with a leading `#`, for example `#minecraft:logs`.
    ///
    /// @return the tag reference
    default String hashedKey() {
        return '#' + key().asString();
    }
}
