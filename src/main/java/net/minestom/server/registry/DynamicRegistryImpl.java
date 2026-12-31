package net.minestom.server.registry;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.BinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.Result;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.gamedata.DataPack;
import net.minestom.server.network.packet.server.CachedPacket;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.common.TagsPacket;
import net.minestom.server.network.packet.server.configuration.RegistryDataPacket;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.utils.json.JsonUtil;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnknownNullability;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@ApiStatus.Internal
final class DynamicRegistryImpl<T> implements DynamicRegistry<T> {
    private static final String UNSAFE_REMOVE_MESSAGE = "Unsafe remove is disabled. Enable by setting the system property 'minestom.registry.unsafe-ops' to 'true'";
    // Could also just use `this`, but this is a good candidate for identityless classes.
    // Also, what use case requires you to mutate registries faster than one monitor?
    private static final Object REGISTRY_LOCK = new Object();

    private volatile @Nullable Registries registries = null;
    private final CachedPacket vanillaRegistryDataPacket = new CachedPacket(() -> createRegistryDataPacket(registries, true));

    private final List<T> idToValue;
    private final List<RegistryKey<T>> idToKey;
    private final Map<RegistryKey<T>, Integer> keyToId;
    private final Map<Key, T> keyToValue;
    private final Map<T, RegistryKey<T>> valueToKey;
    private final List<DataPack> packById;

    private final Map<TagKey<T>, RegistryTag<T>> tags;

    private final Key key;
    private final Codec<T> codec;

    DynamicRegistryImpl(Key key, @Nullable Codec<T> codec) {
        this.key = key;
        this.codec = codec;
        // Expect stale data possibilities with unsafe ops.
        this.idToValue = new ArrayList<>();
        this.idToKey = new ArrayList<>();
        this.keyToId = new HashMap<>();
        this.keyToValue = new HashMap<>();
        this.valueToKey = new HashMap<>();
        this.packById = new ArrayList<>();
        // Tags are always mutable across the lock.
        this.tags = new ConcurrentHashMap<>();
    }

    // Used to create compressed registries
    DynamicRegistryImpl(Key key, @Nullable Codec<T> codec, List<T> idToValue,
                        Map<RegistryKey<T>, Integer> keyToId, List<RegistryKey<T>> idToKey,
                        Map<Key, T> keyToValue, Map<T, RegistryKey<T>> valueToKey,
                        List<DataPack> packById, Map<TagKey<T>, RegistryTag<T>> tags) {
        this.key = key;
        this.codec = codec;
        this.idToValue = idToValue;
        this.idToKey = idToKey;
        this.keyToId = keyToId;
        this.keyToValue = keyToValue;
        this.valueToKey = valueToKey;
        this.packById = packById;
        this.tags = tags;
    }

    @Override
    public Key key() {
        return this.key;
    }

    public @UnknownNullability Codec<T> codec() {
        return codec;
    }

    @Override
    public @Nullable T get(int id) {
        if (id < 0 || id >= idToValue.size())
            return null;
        return idToValue.get(id);
    }

    @Override
    public @Nullable T get(Key key) {
        return keyToValue.get(key);
    }

    @Override
    public @Nullable RegistryKey<T> getKey(int id) {
        if (id < 0 || id >= idToKey.size())
            return null;
        return idToKey.get(id);
    }

    @Override
    public @Nullable RegistryKey<T> getKey(T value) {
        return valueToKey.get(value);
    }

    @Override
    public @Nullable RegistryKey<T> getKey(Key key) {
        if (!keyToValue.containsKey(key))
            return null;
        return new RegistryKeyImpl<>(key);
    }

    @Override
    public int getId(RegistryKey<T> key) {
        return keyToId.getOrDefault(key, -1);
    }

    @Override
    public RegistryKey<T> register(Key key, T object, DataPack pack) {
        if (isFrozen()) throw new UnsupportedOperationException(UNSAFE_REMOVE_MESSAGE);
        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(object, "Object cannot be null");
        Objects.requireNonNull(pack, "Pack cannot be null");

        final RegistryKey<T> registryKey = new RegistryKeyImpl<>(key);
        synchronized (REGISTRY_LOCK) {
            Integer id = keyToId.get(registryKey); // Array set at home
            keyToValue.put(key, object);
            valueToKey.put(object, registryKey);
            if (id == null) {
                idToValue.add(object);
                idToKey.add(registryKey);
                keyToId.put(registryKey, idToValue.size() - 1);
                packById.add(pack);
            } else {
                idToValue.set(id, object);
                idToKey.set(id, registryKey);
                keyToId.put(registryKey, id);
                packById.set(id, pack);
            }

            vanillaRegistryDataPacket.invalidate();
            return registryKey;
        }
    }

    @Override
    public boolean remove(Key key) throws UnsupportedOperationException {
        if (isFrozen()) throw new UnsupportedOperationException(UNSAFE_REMOVE_MESSAGE);
        Objects.requireNonNull(key, "Key cannot be null");

        final RegistryKey<T> registryKey = new RegistryKeyImpl<>(key);
        synchronized (REGISTRY_LOCK) {
            Integer idObject = keyToId.get(registryKey);
            if (idObject == null) return false;
            int id = idObject;

            // Remove value from all mappings (shifting down indices)
            idToValue.remove(id);
            idToKey.remove(registryKey);
            keyToId.remove(registryKey);
            var value = keyToValue.remove(key);
            valueToKey.remove(value);
            packById.remove(id);

            // Remove all references from tags
            boolean tagsChanged = false;
            for (Map.Entry<TagKey<T>, RegistryTag<T>> tag : tags.entrySet()) {
                final RegistryTag<T> members = tag.getValue();
                if (!members.contains(registryKey)) continue;
                final Set<RegistryKey<T>> remaining = new HashSet<>();
                members.forEach(remaining::add);
                remaining.remove(registryKey);
                tag.setValue(new RegistryTagImpl<>(tag.getKey(), remaining));
                tagsChanged = true;
            }
            final var process = MinecraftServer.process();
            if (tagsChanged && process != null) process.connection().invalidateTags();

            vanillaRegistryDataPacket.invalidate();
            return true;
        }
    }

    @Override
    public @Nullable DataPack getPack(int id) {
        if (id < 0 || id >= packById.size())
            return null;
        return packById.get(id);
    }

    @Override
    public int size() {
        return idToValue.size();
    }

    @Override
    public Collection<RegistryKey<T>> keys() {
        return Collections.unmodifiableCollection(idToKey);
    }

    @Override
    public Collection<T> values() {
        return Collections.unmodifiableCollection(idToValue);
    }

    // Tags

    @Override
    public @Nullable RegistryTag<T> getTag(TagKey<T> key) {
        return this.tags.get(key);
    }

    @Override
    public RegistryTag<T> getOrCreateTag(TagKey<T> key) {
        return this.tags.computeIfAbsent(key, tag -> new RegistryTagImpl<>(tag, Set.of()));
    }

    @Override
    public boolean removeTag(TagKey<T> key) {
        return this.tags.remove(key) != null;
    }

    @Override
    public Collection<RegistryTag<T>> tags() {
        return Collections.unmodifiableCollection(this.tags.values());
    }

    @Override // This method is called by a virtual thread in the configuration phase
    public SendablePacket registryDataPacket(Registries registries, boolean excludeVanilla) {
        // We cache the vanilla packet because that is by far the most common case. If some client claims not to have
        // the vanilla datapack we can compute the entire thing.
        if (excludeVanilla) {
            if (this.registries != registries) {
                synchronized (REGISTRY_LOCK) { // Bootleg off the static lock for this mutation
                    if (this.registries != registries) {
                        this.registries = registries;
                        vanillaRegistryDataPacket.invalidate();
                    }
                }
            }
            return vanillaRegistryDataPacket;
        }

        return createRegistryDataPacket(registries, false);
    }

    @SuppressWarnings("unchecked")
    void applyRegistryDataPacket(Registries registries, DynamicRegistry<?> vanillaRegistry, RegistryDataPacket packet) {
        Objects.requireNonNull(registries, "Registries cannot be null");
        final DynamicRegistry<T> vanilla = (DynamicRegistry<T>) Objects.requireNonNull(vanillaRegistry,
                "Vanilla registry cannot be null");
        Objects.requireNonNull(packet, "Packet cannot be null");
        Check.argCondition(!key.asString().equals(packet.registryId()),
                "Cannot apply registry data packet for {0} to registry {1}", packet.registryId(), key);
        Objects.requireNonNull(codec, "Cannot apply registry data packet to server-only registry");

        final Transcoder<BinaryTag> transcoder = new RegistryTranscoder<>(Transcoder.NBT, registries);
        final List<T> newIdToValue = new ArrayList<>(packet.entries().size());
        final List<RegistryKey<T>> newIdToKey = new ArrayList<>(packet.entries().size());
        final Map<RegistryKey<T>, Integer> newKeyToId = new HashMap<>(packet.entries().size());
        final Map<Key, T> newKeyToValue = new HashMap<>(packet.entries().size());
        final Map<T, RegistryKey<T>> newValueToKey = new HashMap<>(packet.entries().size());
        final List<DataPack> newPackById = new ArrayList<>(packet.entries().size());

        for (RegistryDataPacket.Entry entry : packet.entries()) {
            final Key entryKey = Key.key(entry.id());
            final RegistryKey<T> registryKey = new RegistryKeyImpl<>(entryKey);
            final T value;
            final DataPack pack;
            if (entry.data() == null) {
                value = Objects.requireNonNull(vanilla.get(entryKey),
                        "Missing vanilla registry entry " + entryKey + " for registry " + key);
                pack = DataPack.MINECRAFT_CORE;
            } else {
                final Result<T> result = codec.decode(transcoder, entry.data());
                value = result.orElseThrow("Failed to decode registry entry " + entryKey + " for registry " + key);
                final T vanillaValue = vanilla.get(entryKey);
                pack = Objects.equals(vanillaValue, value) ? DataPack.MINECRAFT_CORE : DataPack.MINESTOM_UNNAMED;
            }

            Check.argCondition(newKeyToId.put(registryKey, newIdToValue.size()) != null,
                    "Duplicate registry entry {0} in registry data packet for {1}", entryKey, key);
            newIdToValue.add(value);
            newIdToKey.add(registryKey);
            newKeyToValue.put(entryKey, value);
            newValueToKey.put(value, registryKey);
            newPackById.add(pack);
        }

        synchronized (REGISTRY_LOCK) {
            idToValue.clear();
            idToValue.addAll(newIdToValue);
            idToKey.clear();
            idToKey.addAll(newIdToKey);
            keyToId.clear();
            keyToId.putAll(newKeyToId);
            keyToValue.clear();
            keyToValue.putAll(newKeyToValue);
            valueToKey.clear();
            valueToKey.putAll(newValueToKey);
            packById.clear();
            packById.addAll(newPackById);

            for (RegistryTagImpl.Backed<T> tag : tags.values()) {
                final List<RegistryKey<T>> tagEntries = new ArrayList<>();
                tag.forEach(tagEntries::add);
                for (RegistryKey<T> tagEntry : tagEntries) {
                    if (!newKeyToId.containsKey(tagEntry))
                        tag.remove(tagEntry);
                }
            }

            vanillaRegistryDataPacket.invalidate();
        }
    }

    @Override
    public TagsPacket.Registry tagRegistry() {
        final List<TagsPacket.Tag> tagList = new ArrayList<>(tags.size());
        for (RegistryTag<T> tag : tags.values()) {
            final int[] entries = new int[tag.size()];
            int i = 0;
            for (var registryKey : tag)
                entries[i++] = keyToId.get(registryKey);
            tagList.add(new TagsPacket.Tag(tag.key().key().asString(), entries));
        }
        return new TagsPacket.Registry(key().asString(), tagList);
    }

    private RegistryDataPacket createRegistryDataPacket(Registries registries, boolean excludeVanilla) {
        Objects.requireNonNull(codec, "Cannot create registry data packet for server-only registry");
        Transcoder<BinaryTag> transcoder = new RegistryTranscoder<>(Transcoder.NBT, registries);
        // Copy to avoid concurrent modification issues while iterating, as we are not synchronized on the registry
        final List<T> idToValue;
        final List<DataPack> packById;
        if (!canFreeze()) {
            synchronized (REGISTRY_LOCK) {
                idToValue = List.copyOf(this.idToValue);
                packById = List.copyOf(this.packById);
            }
        } else {
            idToValue = this.idToValue;
            packById = this.packById;
        }
        List<RegistryDataPacket.Entry> entries = new ArrayList<>(idToValue.size());
        for (int i = 0; i < idToValue.size(); i++) {
            BinaryTag data = null;
            // sorta todo, sorta just a note:
            // Right now we very much only support the minecraft:core (vanilla) 'pack'. Any entry which was not loaded
            // from static data will be treated as non vanilla and always sent completely. However, we really should
            // support arbitrary packs and associate all registry data with a datapack. Additionally, we should generate
            // all data for the experimental datapacks built in to vanilla such as the next update experimental (1.21 at
            // the time of writing). Datagen currently behaves kind of badly in that the registry inspecting generators
            // like material, block, etc generate entries which are behind feature flags, whereas the ones which inspect
            // static assets (the traditionally dynamic registries), do not generate those assets.
            T entry = idToValue.get(i);
            DataPack pack = packById.get(i);
            if (!excludeVanilla || pack != DataPack.MINECRAFT_CORE) {
                final Result<BinaryTag> entryResult = codec.encode(transcoder, entry);
                if (entryResult instanceof Result.Ok(BinaryTag tag)) {
                    data = tag;
                } else {
                    throw new IllegalStateException("Failed to encode registry entry " + i + " (" + getKey(i) + ") for registry " + key);
                }
            }
            //noinspection DataFlowIssue
            entries.add(new RegistryDataPacket.Entry(getKey(i).key().asString(), data));
        }
        return new RegistryDataPacket(key.asString(), entries);
    }

    /**
     * Attempts to create a copy with compressed data structures.
     *
     * @return A safe copy of this registry
     */
    @Contract(pure = true)
    DynamicRegistryImpl<T> compact() {
        // Create new instances so they are trimmed to size without downcasting.
        return new DynamicRegistryImpl<>(key, codec,
                new ArrayList<>(idToValue),
                new HashMap<>(keyToId),
                new ArrayList<>(idToKey),
                new HashMap<>(keyToValue),
                new HashMap<>(valueToKey),
                new ArrayList<>(packById),
                new ConcurrentHashMap<>(tags)
        );
    }

    static boolean isFrozen() {
        return canFreeze() && MinecraftServer.process() != null && MinecraftServer.isStarted();
    }

    static boolean canFreeze() {
        return !ServerProperties.REGISTRY_UNSAFE_OPS.get() && !ServerProperties.INSIDE_TEST.get();
    }

    @SuppressWarnings("removal")
    void loadStaticJsonRegistry(@Nullable Registries registries, @Nullable Comparator<String> idComparator, Codec<T> codec) {
        // Tags must exist before entries are decoded because registry codecs can resolve tags while loading values.
        tags.putAll(RegistryData.loadTags(key()));
        try (InputStream resourceStream = RegistryData.loadRegistryFile(String.format("%s.json", key().value()))) {
            Check.notNull(resourceStream, "Registry resource {0}.json does not exist!", key().value());
            final JsonElement json = JsonUtil.fromJson(new InputStreamReader(resourceStream, StandardCharsets.UTF_8));
            if (!(json instanceof JsonObject root))
                throw new IllegalStateException("Failed to load registry " + key() + ": expected a JSON object, got " + json);

            loadJsonEntries(registries, idComparator, codec, root);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Registers every entry of a JSON object as a vanilla pack entry.
     * <p>
     * An entry may reference another entry of this registry listed after it, so entries that fail to decode are
     * retried once the rest of the pass has registered. A pass that registers nothing means the remaining entries
     * are broken or reference each other in a cycle, and loading fails with the first decode error of that pass.
     *
     * @throws IllegalStateException when an entry cannot be decoded
     */
    void loadJsonEntries(@Nullable Registries registries, @Nullable Comparator<String> idComparator, Codec<T> codec, JsonObject root) {
        final Transcoder<JsonElement> transcoder = registries != null ? new RegistryTranscoder<>(Transcoder.JSON, registries) : Transcoder.JSON;
        List<Map.Entry<String, JsonElement>> pending = new ArrayList<>(root.entrySet());
        if (idComparator != null) pending.sort(Map.Entry.comparingByKey(idComparator));
        while (!pending.isEmpty()) {
            final List<Map.Entry<String, JsonElement>> failed = new ArrayList<>();
            Result<T> firstFailure = null;
            for (Map.Entry<String, JsonElement> entry : pending) {
                final Result<T> valueResult = codec.decode(transcoder, entry.getValue());
                if (valueResult instanceof Result.Ok(T value)) {
                    register(entry.getKey(), value, DataPack.MINECRAFT_CORE);
                } else {
                    if (firstFailure == null) firstFailure = valueResult;
                    failed.add(entry);
                }
            }
            if (failed.size() == pending.size()) {
                throw new IllegalStateException("Failed to decode registry entry " + failed.getFirst().getKey() + " for registry " + key() + ": " + firstFailure);
            }
            pending = failed;
        }
    }
}
