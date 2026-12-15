package net.minestom.server.registry;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

record HolderSetImpl<T>(List<Holder<T>> values) implements HolderSet<T> {
    private static final HolderSetImpl<Object> EMPTY = new HolderSetImpl<>(List.of());

    @SuppressWarnings("unchecked")
    static <T> HolderSet<T> empty() {
        return (HolderSet<T>) EMPTY;
    }

    static <T> HolderSet<T> of(Collection<? extends Holder<T>> holders) {
        if (holders.isEmpty()) return empty();
        return new HolderSetImpl<>(holders.stream().map(HolderSetImpl::normalize).toList());
    }

    @Override
    public List<Holder<T>> resolve(Registry<T> registry) {
        return values;
    }

    @Override
    public boolean contains(Registry<T> ignored, Holder<T> holder) {
        return values.contains(normalize(holder));
    }

    // Storing plain keys makes a set built from static values equal to the same set read back from the network
    // TODO(registriesv3) remove this since static values stop being registry keys
    private static <T> Holder<T> normalize(Holder<T> holder) {
        Objects.requireNonNull(holder, "holder");
        return holder instanceof RegistryKey<T> key ? RegistryKeyImpl.normalize(key) : holder;
    }
}
