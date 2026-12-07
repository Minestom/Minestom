package net.minestom.server.registry;

import net.kyori.adventure.key.Key;

import java.util.Objects;

record RegistryKeyImpl<T>(Key key) implements RegistryKey<T> {

    // Static registry values are their own registry keys but compare by identity, so sets store and look up plain keys
    // TODO(registriesv3) remove this since static values stop being registry keys
    static <T> RegistryKeyImpl<T> normalize(RegistryKey<T> key) {
        return key instanceof RegistryKeyImpl<T> plain ? plain : new RegistryKeyImpl<>(key.key());
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RegistryKey<?> that)) return false;
        return Objects.equals(key, that.key());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(key);
    }

}
