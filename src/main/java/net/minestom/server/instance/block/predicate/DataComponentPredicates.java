package net.minestom.server.instance.block.predicate;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.registry.Registries;

import java.util.Objects;
import java.util.function.BiPredicate;

public record DataComponentPredicates(DataComponentMap exact,
                                      ComponentPredicateSet predicates) implements BiPredicate<DataComponent.Holder, Registries> {

    public DataComponentPredicates {
        Objects.requireNonNull(exact, "Exact cannot be null. Use DataComponentMap.EMPTY to skip exact data component checks.");
        Objects.requireNonNull(predicates, "Component predicates cannot be null. Use ComponentPredicateSet.EMPTY to skip exact data component checks.");
    }

    public static final DataComponentPredicates EMPTY = new DataComponentPredicates(DataComponentMap.EMPTY, ComponentPredicateSet.EMPTY);

    public static final Codec<DataComponentPredicates> CODEC = StructCodec.struct(
            "components", DataComponent.MAP_NBT_TYPE.optional(DataComponentMap.EMPTY), DataComponentPredicates::exact,
            "predicates", ComponentPredicateSet.CODEC.optional(ComponentPredicateSet.EMPTY), DataComponentPredicates::predicates,
            DataComponentPredicates::new
    );

    public static final NetworkBuffer.Type<DataComponentPredicates> NETWORK_TYPE = NetworkBufferTemplate.template(
            DataComponent.MAP_NETWORK_TYPE, DataComponentPredicates::exact,
            ComponentPredicateSet.NETWORK_TYPE, DataComponentPredicates::predicates,
            DataComponentPredicates::new
    );

    /**
     * Tests the components. Tag references resolve against {@code registries}.
     *
     * @param holder     the components to test
     * @param registries the registry context of the components
     * @return whether the components match
     */
    @Override
    public boolean test(DataComponent.Holder holder, Registries registries) {
        for (DataComponent.Value entry : exact.entrySet()) {
            if (!Objects.equals(holder.get(entry.component()), entry.value())) {
                return false;
            }
        }
        return predicates.test(holder, registries);
    }
}
