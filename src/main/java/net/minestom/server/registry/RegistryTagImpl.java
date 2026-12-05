package net.minestom.server.registry;

import java.util.Iterator;
import java.util.Objects;
import java.util.Set;

record RegistryTagImpl<T>(TagKey<T> key, Set<RegistryKey<T>> members) implements RegistryTag<T> {
    RegistryTagImpl {
        Objects.requireNonNull(key, "key");
        members = Set.copyOf(members);
    }

    @Override
    public boolean contains(RegistryKey<T> key) {
        return members.contains(RegistryKeyImpl.normalize(key));
    }

    @Override
    public int size() {
        return members.size();
    }

    @Override
    public Iterator<RegistryKey<T>> iterator() {
        return members.iterator();
    }
}
