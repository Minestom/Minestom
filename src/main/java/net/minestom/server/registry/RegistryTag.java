package net.minestom.server.registry;

/// The members of one tag in one registry, as [Registry#getTag(TagKey)] returns them. Members are only valid in the
/// registry that defines the tag, so data that refers to a tag stores its [TagKey] and looks the members up when it
/// needs them.
///
/// A registry tag is not a [HolderSet]. Use the [TagKey] wherever a holder set is expected.
///
/// @param <T> the registry entry type
public sealed interface RegistryTag<T> extends Iterable<RegistryKey<T>> permits RegistryTagImpl {
    /// Returns the key of this tag.
    ///
    /// @return the tag key
    TagKey<T> key();

    /// Returns whether this tag lists a key. Keys match by their namespaced key, so a static registry value such as a
    /// block matches its registry key.
    ///
    /// @param key the registry key
    /// @return `true` when the key is a member
    boolean contains(RegistryKey<T> key);

    /// Returns the number of members.
    ///
    /// @return the member count
    int size();
}
