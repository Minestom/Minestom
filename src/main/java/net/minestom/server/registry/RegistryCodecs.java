package net.minestom.server.registry;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.Result;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.utils.Either;
import org.intellij.lang.annotations.Subst;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class RegistryCodecs {

    private static Result<Key> decodeKey(String value) {
        try {
            return new Result.Ok<>(Key.key(value));
        } catch (InvalidKeyException exception) {
            return new Result.Error<>(exception.getMessage());
        }
    }

    record RegistryKeyImpl<T>(Registries.Selector<T> selector) implements Codec<RegistryKey<T>> {
        RegistryKeyImpl {
            Objects.requireNonNull(selector, "selector");
        }

        @Override
        public <D> Result<RegistryKey<T>> decode(Transcoder<D> coder, D value) {
            if (!(coder instanceof RegistryTranscoder<D> context))
                return new Result.Error<>("Missing registries in transcoder");
            final var registry = selector.select(context.registries());
            final Result<String> referenceResult = coder.getString(value);
            if (!(referenceResult instanceof Result.Ok(@Subst("a")String reference)))
                return referenceResult.cast();
            final RegistryKey<T> key = registry.getKey(Key.key(reference));
            if (key == null) return new Result.Error<>("Unknown key " + reference + " for registry " + registry.key());
            return new Result.Ok<>(key);
        }

        @Override
        public <D> Result<D> encode(Transcoder<D> coder, @Nullable RegistryKey<T> value) {
            if (value == null) return new Result.Error<>("null");
            if (!(coder instanceof RegistryTranscoder<D>))
                return new Result.Error<>("Missing registries in transcoder");
            return new Result.Ok<>(coder.createString(value.key().asString()));
        }
    }

    record HolderCodec<T>(
            Registries.Selector<T> selector,
            Codec<T> registryCodec
    ) implements Codec<Holder<T>> {
        HolderCodec {
            Objects.requireNonNull(selector, "selector");
            Objects.requireNonNull(registryCodec, "registryCodec");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <D> Result<Holder<T>> decode(Transcoder<D> coder, D value) {
            if (!(coder instanceof RegistryTranscoder<D> context))
                return new Result.Error<>("Missing registries in transcoder");
            final var registry = selector.select(context.registries());
            final Result<T> directResult = registryCodec.decode(coder, value);
            if (directResult instanceof Result.Ok(T direct))
                return new Result.Ok<>((Holder<T>) direct);
            final Result<String> referenceResult = coder.getString(value);
            if (!(referenceResult instanceof Result.Ok(@Subst("a")String reference)))
                return referenceResult.cast();
            final RegistryKey<T> key = registry.getKey(Key.key(reference));
            if (key == null) return new Result.Error<>("Unknown key " + reference + " for registry " + registry.key());
            return new Result.Ok<>(key);
        }

        @Override
        public <D> Result<D> encode(Transcoder<D> coder, @Nullable Holder<T> value) {
            if (value == null) return new Result.Error<>("null");
            if (!(coder instanceof RegistryTranscoder<D>))
                return new Result.Error<>("Missing registries in transcoder");
            return switch (value.unwrap()) {
                case Either.Left(RegistryKey<T> key) -> new Result.Ok<>(coder.createString(key.key().asString()));
                case Either.Right(T direct) -> registryCodec.encode(coder, direct);
            };
        }
    }

    record TagKeyCodec<T>(Registries.Selector<T> selector) implements Codec<TagKey<T>> {
        TagKeyCodec {
            Objects.requireNonNull(selector, "selector");
        }

        @Override
        public <D> Result<TagKey<T>> decode(Transcoder<D> coder, D value) {
            if (!(coder instanceof RegistryTranscoder<D> context))
                return new Result.Error<>("Missing registries in transcoder");
            final var registry = selector.select(context.registries());
            final Result<Key> keyResult = Codec.KEY.decode(coder, value);
            if (!(keyResult instanceof Result.Ok(Key parsedKey))) return keyResult.cast();
            final TagKey<T> tagKey = TagKey.of(parsedKey);
            if (registry.getTag(tagKey) == null)
                return new Result.Error<>("Unknown tag " + parsedKey.asString() + " for registry " + registry.key());
            return new Result.Ok<>(tagKey);
        }

        @Override
        public <D> Result<D> encode(Transcoder<D> coder, @Nullable TagKey<T> value) {
            if (value == null) return new Result.Error<>("null");
            if (!(coder instanceof RegistryTranscoder<D> context))
                return new Result.Error<>("Missing registries in transcoder");
            final var registry = selector.select(context.registries());
            if (registry.getTag(value) == null)
                return new Result.Error<>("Unknown tag " + value.key() + " for registry " + registry.key());
            return new Result.Ok<>(coder.createString(value.key().asString()));
        }
    }

    record HolderSetCodec<T>(Registries.Selector<T> selector,
                             @Nullable Codec<T> directCodec) implements Codec<HolderSet<T>> {
        HolderSetCodec {
            Objects.requireNonNull(selector, "selector");
        }

        @Override
        public <D> Result<HolderSet<T>> decode(Transcoder<D> coder, D value) {
            final Registry<T> registry = registry(coder);
            if (coder.getString(value) instanceof Result.Ok(String string) && string.startsWith("#")) {
                final Result<Key> keyResult = decodeKey(string.substring(1));
                if (!(keyResult instanceof Result.Ok(Key parsedKey))) return keyResult.cast();
                final TagKey<T> tagKey = TagKey.of(parsedKey);
                if (registry != null && registry.getTag(tagKey) == null)
                    return new Result.Error<>("Unknown tag " + tagKey + " for registry " + registry.key());
                return new Result.Ok<>(tagKey);
            }
            if (coder.getList(value) instanceof Result.Ok(List<D> entries)) {
                final List<Holder<T>> holders = new ArrayList<>(entries.size());
                for (D entry : entries) {
                    final Result<Holder<T>> holderResult = decodeElement(coder, registry, entry);
                    if (!(holderResult instanceof Result.Ok(Holder<T> holder)))
                        return holderResult.mapError(e -> "Invalid holder set entry: " + e).cast();
                    holders.add(holder);
                }
                return new Result.Ok<>(HolderSet.direct(holders));
            }
            // A single entry uses the compact form, without a list
            return decodeElement(coder, registry, value).mapResult(holder -> HolderSet.direct(List.of(holder)));
        }

        @SuppressWarnings("unchecked")
        private <D> Result<Holder<T>> decodeElement(Transcoder<D> coder, @Nullable Registry<T> registry, D value) {
            final Result<String> stringResult = coder.getString(value);
            if (stringResult instanceof Result.Ok(String reference)) {
                final Result<Key> keyResult = decodeKey(reference);
                if (!(keyResult instanceof Result.Ok(Key parsedKey))) return keyResult.cast();
                if (registry == null) return new Result.Ok<>(RegistryKey.of(parsedKey));
                final RegistryKey<T> key = registry.getKey(parsedKey);
                if (key == null)
                    return new Result.Error<>("Unknown key " + parsedKey.asString() + " for registry " + registry.key());
                return new Result.Ok<>(key);
            }
            if (directCodec == null) return stringResult.cast();
            final Result<T> directResult = directCodec.decode(coder, value);
            if (!(directResult instanceof Result.Ok(T direct))) return directResult.cast();
            return new Result.Ok<>((Holder<T>) direct);
        }

        @Override
        public <D> Result<D> encode(Transcoder<D> coder, @Nullable HolderSet<T> value) {
            if (value == null) return new Result.Error<>("null");
            final Registry<T> registry = registry(coder);
            return switch (value.unwrap()) {
                case Either.Left(TagKey<T> tagKey) -> {
                    if (registry != null && registry.getTag(tagKey) == null)
                        yield new Result.Error<>("Unknown tag " + tagKey + " for registry " + registry.key());
                    yield new Result.Ok<>(coder.createString(tagKey.hashedKey()));
                }
                case Either.Right(List<Holder<T>> holders) when holders.isEmpty() -> new Result.Ok<>(coder.emptyList());
                case Either.Right(List<Holder<T>> holders) -> {
                    if (holders.size() == 1) yield encodeElement(coder, registry, holders.getFirst());
                    final Transcoder.ListBuilder<D> result = coder.createList(holders.size());
                    for (Holder<T> holder : holders) {
                        final Result<D> encoded = encodeElement(coder, registry, holder);
                        if (!(encoded instanceof Result.Ok(D element)))
                            yield encoded.mapError(e -> "Invalid holder set entry: " + e).cast();
                        result.add(element);
                    }
                    yield new Result.Ok<>(result.build());
                }
            };
        }

        private <D> Result<D> encodeElement(Transcoder<D> coder, @Nullable Registry<T> registry, Holder<T> holder) {
            return switch (holder.unwrap()) {
                case Either.Left(RegistryKey<T> key) -> {
                    if (registry != null && registry.getId(key) == -1)
                        yield new Result.Error<>("Unknown key " + key.key() + " for registry " + registry.key());
                    yield new Result.Ok<>(coder.createString(key.key().asString()));
                }
                case Either.Right(T direct) -> directCodec != null
                        ? directCodec.encode(coder, direct)
                        : new Result.Error<>("Direct values are not supported in this holder set");
            };
        }

        // Without a registry context, keys and tags pass through unchecked
        private <D> @Nullable Registry<T> registry(Transcoder<D> coder) {
            return coder instanceof RegistryTranscoder<D> context ? selector.select(context.registries()) : null;
        }
    }
}
