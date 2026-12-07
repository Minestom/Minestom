/// Registries map namespaced keys to values and group those values into tags.
///
/// ## Names and references
///
/// Stored data refers to registry entries by name and resolves the name in a registry when it is used. Numeric IDs
/// and tag members are only valid in the registry that produced them, so use them within one operation and store the
/// name instead.
///
/// - [RegistryKey] names one entry, and [TagKey] names a tag. Neither holds a registry, so equal names in different
///   registries compare equal. The type parameter only exists at compile time.
/// - [Holder] is what data stores for one entry, either a registry key or a direct value.
/// - [HolderSet] is what data stores for several entries, either a tag key or a direct list of holders.
/// - [RegistryTag] holds the members of a tag in one registry. Get it from [Registry#getTag(TagKey)] when you need it
///   instead of storing it.
@NotNullByDefault
package net.minestom.server.registry;

import org.jetbrains.annotations.NotNullByDefault;
