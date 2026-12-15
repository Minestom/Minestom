package net.minestom.server.registry;

import net.kyori.adventure.key.Key;

import java.util.Objects;

record TagKeyImpl<T>(Key key) implements TagKey<T> {
    TagKeyImpl {
        Objects.requireNonNull(key, "key");
    }

    @Override
    public String toString() {
        return hashedKey();
    }
}
