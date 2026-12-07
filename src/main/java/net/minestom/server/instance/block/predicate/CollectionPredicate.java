package net.minestom.server.instance.block.predicate;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.registry.Registries;
import net.minestom.server.utils.Range;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * A generic predicate to match against a collection of items.
 * <p>
 * If any fields are null, they are ignored in {@link #test}. If all fields are null, {@link #test} returns {@code true}.
 * The registry context passed to {@link #test(Collection, Registries)} reaches every sub-predicate.
 *
 * @param contains A set of sub-predicates which all must return true for this CollectionPredicate to return true
 * @param counts   A set of sub-predicates which all must match a certain number of times for this CollectionPredicate to return true
 * @param size     An acceptable range for the collection's size
 * @param <T>      Type of item in the collection
 * @param <P>      A predicate that matches against items of type {@code T}
 */
public record CollectionPredicate<T, P extends BiPredicate<T, Registries>>(@Nullable Contains<T, P> contains,
                                                                         @Nullable Count<T, P> counts,
                                                                         @Nullable Range.Int size) implements BiPredicate<Collection<T>, Registries> {

    public static <T, P extends BiPredicate<T, Registries>> Codec<CollectionPredicate<T, P>> codec(Codec<P> itemCodec) {
        return StructCodec.struct(
                "contains", Contains.codec(itemCodec).optional(), CollectionPredicate::contains,
                "count", Count.codec(itemCodec).optional(), CollectionPredicate::counts,
                "size", Range.Int.CODEC.optional(), CollectionPredicate::size,
                CollectionPredicate::new
        );
    }

    /**
     * Tests the collection. Every sub-predicate tests the items against {@code registries}.
     *
     * @param collection the items to test
     * @param registries the registry context of the items
     * @return whether the collection matches
     */
    @Override
    public boolean test(Collection<T> collection, Registries registries) {
        return (contains == null || contains.test(collection, registries)) &&
                (counts == null || counts.test(collection, registries)) &&
                (size == null || size.inRange(collection.size()));
    }

    /**
     * A predicate that requires that all of its sub-predicates match at least once.
     */
    public record Contains<T, P extends BiPredicate<T, Registries>>(List<P> predicates) implements BiPredicate<Collection<T>, Registries> {

        public Contains {
            predicates = List.copyOf(predicates);
        }

        public static <T, P extends BiPredicate<T, Registries>> Codec<Contains<T, P>> codec(Codec<P> itemCodec) {
            return itemCodec.listOrSingle().transform(Contains::new, Contains::predicates);
        }

        /**
         * Tests the collection. Every sub-predicate tests the items against {@code registries}.
         *
         * @param collection the items to test
         * @param registries the registry context of the items
         * @return whether every sub-predicate matches at least one item
         */
        @Override
        public boolean test(Collection<T> collection, Registries registries) {
            if (predicates.isEmpty()) {
                return true;
            } else if (collection.isEmpty()) {
                return false;
            }
            outer: for (P predicate : predicates) {
                for (T item : collection) {
                    if (predicate.test(item, registries)) {
                        continue outer;
                    }
                }
                return false;
            }
            return true;
        }
    }

    /**
     * A predicate that counts the number of matching sub-predicates
     * and tests whether it's in the <code>count</code> range.
     */
    public record Count<T, P extends BiPredicate<T, Registries>>(List<Entry<T, P>> entries) implements BiPredicate<Collection<T>, Registries> {

        public Count {
            entries = List.copyOf(entries);
        }

        public record Entry<T, P extends BiPredicate<T, Registries>>(P predicate,
                                                                   Range.Int count) implements BiPredicate<Collection<T>, Registries> {
            public static <T, P extends BiPredicate<T, Registries>> Codec<Entry<T, P>> codec(Codec<P> itemCodec) {
                return StructCodec.struct(
                        "test", itemCodec, Entry::predicate,
                        "count", Range.Int.CODEC, Entry::count,
                        Entry::new
                );
            }

            /**
             * Tests the collection. The sub-predicate tests the items against {@code registries}.
             *
             * @param collection the items to test
             * @param registries the registry context of the items
             * @return whether the number of matching items is in range
             */
            @Override
            public boolean test(Collection<T> collection, Registries registries) {
                int count = 0;
                for (T item : collection) {
                    if (this.predicate.test(item, registries)) {
                        count++;
                    }
                }
                return this.count.inRange(count);
            }
        }

        public static <T, P extends BiPredicate<T, Registries>> Codec<Count<T, P>> codec(Codec<P> itemCodec) {
            return Entry.codec(itemCodec).listOrSingle().transform(Count::new, Count::entries);
        }

        /**
         * Tests the collection. Every sub-predicate tests the items against {@code registries}.
         *
         * @param collection the items to test
         * @param registries the registry context of the items
         * @return whether every entry's match count is in range
         */
        @Override
        public boolean test(Collection<T> collection, Registries registries) {
            for (Entry<T, P> entry : entries) {
                if (!entry.test(collection, registries)) {
                    return false;
                }
            }
            return true;
        }
    }

    @Contract(pure = true)
    public static <T, P extends BiPredicate<T, Registries>> CollectionPredicate.Builder<T, P> builder() {
        return new CollectionPredicate.Builder<>();
    }

    public static final class Builder<T, P extends BiPredicate<T, Registries>> {

        private final List<P> containsList = new ArrayList<>();
        private final List<Count.Entry<T, P>> countList = new ArrayList<>();
        private @Nullable Range.Int size;

        private Builder() {
        }

        /**
         * Specifies that <code>predicate</code> must match at least once.
         */
        public Builder<T, P> mustContain(P predicate) {
            containsList.add(predicate);
            return this;
        }

        /**
         * Specifies that the number of times that <code>predicate</code> matches must fall in the <code>count</code> range.
         */
        public Builder<T, P> mustMatchCount(P predicate, Range.Int count) {
            countList.add(new Count.Entry<>(predicate, count));
            return this;
        }

        /**
         * Specifies that the collection's size must be inside the <code>size</code> range.
         */
        public Builder<T, P> matchSize(@Nullable Range.Int size) {
            this.size = size;
            return this;
        }

        public CollectionPredicate<T, P> build() {
            return new CollectionPredicate<>(new Contains<>(containsList), new Count<>(countList), size);
        }
    }
}
