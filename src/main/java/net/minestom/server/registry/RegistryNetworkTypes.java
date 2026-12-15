package net.minestom.server.registry;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.Either;
import net.minestom.server.utils.validate.Check;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class RegistryNetworkTypes {

    record RegistryKeyImpl<T>(Registries.Selector<T> selector) implements NetworkBuffer.Type<RegistryKey<T>> {
        @Override
        public void write(NetworkBuffer buffer, RegistryKey<T> value) {
            final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
            final var registry = selector.select(registries);
            final int id = registry.getId(value);
            Check.stateCondition(id == -1, "Key {0} is not registered in registry {1}", value, registry.key());
            buffer.write(NetworkBuffer.VAR_INT, id);
        }

        @Override
        public RegistryKey<T> read(NetworkBuffer buffer) {
            final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
            final var registry = selector.select(registries);
            final int id = buffer.read(NetworkBuffer.VAR_INT);
            final var key = registry.getKey(id);
            Check.stateCondition(key == null, "Unknown id {0} for registry {1}", id - 1, registry.key());
            return key;
        }
    }

    record HolderNetworkTypeImpl<T extends Holder<T>>(
            Registries.Selector<T> selector,
            NetworkBuffer.Type<T> registryNetworkType
    ) implements NetworkBuffer.Type<Holder<T>> {
        @Override
        public void write(NetworkBuffer buffer, Holder<T> value) {
            final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
            switch (value.unwrap()) {
                case Either.Left(RegistryKey<T> key) -> {
                    final var registry = selector.select(registries);
                    final int id = registry.getId(key);
                    Check.stateCondition(id == -1, "Key {0} is not registered in registry {1}", key, registry.key());
                    buffer.write(NetworkBuffer.VAR_INT, id + 1);
                }
                case Either.Right(T direct) -> {
                    buffer.write(NetworkBuffer.VAR_INT, 0);
                    buffer.write(registryNetworkType, direct);
                }
            }
        }

        @Override
        public Holder<T> read(NetworkBuffer buffer) {
            final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
            final int id = buffer.read(NetworkBuffer.VAR_INT);
            if (id == 0)
                return buffer.read(registryNetworkType);
            final var registry = selector.select(registries);
            final var key = registry.getKey(id - 1);
            Check.stateCondition(key == null, "Unknown id {0} for registry {1}", id - 1, registry.key());
            return key;
        }
    }

    record HolderSetNetworkType<T>(Registries.Selector<T> selector) implements NetworkBuffer.Type<HolderSet<T>> {
        @Override
        public void write(NetworkBuffer buffer, HolderSet<T> value) {
            switch (value.unwrap()) {
                case Either.Left(TagKey<T> tagKey) -> {
                    final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
                    final var registry = selector.select(registries);
                    Check.stateCondition(registry.getTag(tagKey) == null, "No such tag {0} for registry {1}", tagKey, registry.key());
                    buffer.write(NetworkBuffer.VAR_INT, 0);
                    buffer.write(TagKey.networkType(selector), tagKey);
                }
                case Either.Right(List<Holder<T>> holders) when holders.isEmpty() ->
                        buffer.write(NetworkBuffer.VAR_INT, 1);
                case Either.Right(List<Holder<T>> holders) -> {
                    final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
                    final var registry = selector.select(registries);
                    buffer.write(NetworkBuffer.VAR_INT, holders.size() + 1);
                    for (Holder<T> holder : holders) {
                        final RegistryKey<T> key = holder.asKey();
                        Check.stateCondition(key == null, "Direct values cannot be written in a holder set of registry {0}", registry.key());
                        final int id = registry.getId(key);
                        Check.stateCondition(id == -1, "Key {0} is not registered in registry {1}", key, registry.key());
                        buffer.write(NetworkBuffer.VAR_INT, id);
                    }
                }
            }
        }

        @Override
        public HolderSet<T> read(NetworkBuffer buffer) {
            final int encodedCount = buffer.read(NetworkBuffer.VAR_INT);
            Check.stateCondition(encodedCount < 0, "Invalid holder set size: {0}", encodedCount);
            if (encodedCount == 1) return HolderSet.empty();
            final var registries = Objects.requireNonNull(buffer.registries(), "Buffer is missing registries");
            final var registry = selector.select(registries);
            if (encodedCount == 0) {
                final TagKey<T> tagKey = buffer.read(TagKey.networkType(selector));
                Check.stateCondition(registry.getTag(tagKey) == null, "No such tag {0} for registry {1}", tagKey, registry.key());
                return tagKey;
            }
            final int count = encodedCount - 1;
            Check.stateCondition(count > registry.size(),
                    "Holder set size ({0}) is higher than registry size ({1})", count, registry.size());
            final int initialSize = (int) Math.min(count, buffer.readableBytes());
            final List<Holder<T>> keys = new ArrayList<>(initialSize);
            for (int i = 0; i < count; i++) {
                final int id = buffer.read(NetworkBuffer.VAR_INT);
                final var key = registry.getKey(id);
                Check.stateCondition(key == null, "Unknown id {0} for registry {1}", id, registry.key());
                keys.add(key);
            }
            return HolderSet.direct(keys);
        }
    }

}
