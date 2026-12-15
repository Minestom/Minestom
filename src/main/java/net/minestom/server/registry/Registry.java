package net.minestom.server.registry;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.key.Keyed;
import net.minestom.server.gamedata.DataPack;
import net.minestom.server.network.packet.server.common.TagsPacket;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnmodifiableView;

import java.util.Collection;

public sealed interface Registry<T> extends Keyed permits StaticRegistry, DynamicRegistry {

    @Nullable T get(int id);
    @Nullable T get(Key key);
    default @Nullable T get(RegistryKey<T> key) {
        return get(key.key());
    }

    @Nullable RegistryKey<T> getKey(int id);
    @Nullable RegistryKey<T> getKey(T value);
    @Nullable RegistryKey<T> getKey(Key key);

    /**
     * Returns the protocol ID associated with the given {@link RegistryKey}, or -1 if none is registered.
     */
    int getId(RegistryKey<T> key);

    @Nullable DataPack getPack(int id);
    default @Nullable DataPack getPack(RegistryKey<T> key) {
        final int id = getId(key);
        return id == -1 ? null : getPack(id);
    }

    /**
     * Returns the number of entries present in this registry.
     */
    int size();

    /**
     * <p>Returns the keys in this registry as an immutable list.</p>
     *
     * <p>Note: The list order is not guaranteed, and the contents are not guaranteed to update with the registry,
     * it should be fetched again for updated values.</p>
     *
     * @return An immutable collection of the keys in this registry.
     */
    Collection<RegistryKey<T>> keys();

    /**
     * <p>Returns the entries in this registry as an immutable list.</p>
     *
     * <p>Note: The list order is not guaranteed, and the contents are not guaranteed to update with the registry,
     * it should be fetched again for updated values.</p>
     *
     * @return An immutable list of the entries in this registry.
     */
    Collection<T> values();

    // Tags

    /**
     * Returns the members of a tag in this registry.
     *
     * @param key the tag key
     * @return the tag, or {@code null} when this registry does not define it
     */
    @Nullable RegistryTag<T> getTag(TagKey<T> key);

    /**
     * Returns the members of a tag in this registry by its raw key.
     *
     * @param key the tag key without a leading {@code #}
     * @return the tag, or {@code null} when this registry does not define it
     */
    default @Nullable RegistryTag<T> getTag(Key key) {
        return getTag(TagKey.of(key));
    }

    /**
     * Returns the members of a tag, and defines the tag without members when this registry does not define it yet.
     *
     * <p><b>Note that if a tag is created by this operation, it will not be added to clients who previously received tags.
     * You must resend updated registry tags manually for this to take effect. Referencing a tag for which the client
     * is not aware will result in an immediate clientside disconnect.</b></p>
     *
     * @param key the tag key
     * @return the tag, which has no members when this call defined it
     */
    RegistryTag<T> getOrCreateTag(TagKey<T> key);

    /**
     * Removes the given tag from this registry if it exists.
     *
     * <p>Note that this does _not_ remove the tag from clients who have previously received tags.
     * You must resend updated registry tags manually for this to take effect.</p>
     *
     * @param key The registry tag to remove.
     * @return True if the tag was removed, false if it did not exist in this registry.
     */
    boolean removeTag(TagKey<T> key);

    /**
     * Returns every tag of this registry. The collection follows tags that are defined or removed later, but it cannot
     * be modified. The order of its tags is unspecified.
     *
     * @return the tags
     */
    @UnmodifiableView Collection<RegistryTag<T>> tags();

    @ApiStatus.Internal
    TagsPacket.Registry tagRegistry();

}
