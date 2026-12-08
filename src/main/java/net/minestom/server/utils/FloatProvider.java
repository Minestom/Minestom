package net.minestom.server.utils;

import net.kyori.adventure.key.Key;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registry;
import net.minestom.server.utils.validate.Check;

import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/**
 * Supplies a float, either a constant or a value sampled from a distribution.
 * A constant is encoded as a plain number. Every other provider is encoded as a map with a {@code type} field.
 */
public sealed interface FloatProvider {
    Registry<StructCodec<? extends FloatProvider>> REGISTRY = DynamicRegistry.fromMap(Key.key("float_provider"),
            Map.entry(Key.key("constant"), Constant.CODEC),
            Map.entry(Key.key("uniform"), Uniform.CODEC),
            Map.entry(Key.key("clamped_normal"), ClampedNormal.CODEC),
            Map.entry(Key.key("trapezoid"), Trapezoid.CODEC)
    );
    StructCodec<FloatProvider> REGISTRY_CODEC = Codec.RegistryTaggedUnion(REGISTRY, FloatProvider::codec);

    Codec<FloatProvider> CODEC = Codec.Either(Codec.FLOAT, REGISTRY_CODEC).transform(
            it -> it.unify(Constant::new, Function.identity()),
            it -> it instanceof Constant(float value) ? Either.left(value) : Either.right(it)
    );

    /**
     * Always supplies the same value.
     *
     * @param value the value
     */
    record Constant(float value) implements FloatProvider {
        public static final StructCodec<Constant> CODEC = StructCodec.struct(
                "value", Codec.FLOAT, Constant::value,
                Constant::new);

        @Override
        public float sample(Random ignored) {
            return value;
        }

        @Override
        public StructCodec<Constant> codec() {
            return CODEC;
        }
    }

    /**
     * Supplies a value spread evenly over a range.
     *
     * @param minInclusive the lowest value
     * @param maxExclusive the exclusive upper bound, must be greater than {@code minInclusive}
     */
    record Uniform(float minInclusive, float maxExclusive) implements FloatProvider {
        public static final StructCodec<Uniform> CODEC = StructCodec.struct(
                "min_inclusive", Codec.FLOAT, Uniform::minInclusive,
                "max_exclusive", Codec.FLOAT, Uniform::maxExclusive,
                Uniform::new);

        public Uniform {
            Check.argCondition(maxExclusive <= minInclusive, "Max must be larger than min");
        }

        @Override
        public float sample(Random random) {
            return minInclusive + random.nextFloat() * (maxExclusive - minInclusive);
        }

        @Override
        public StructCodec<Uniform> codec() {
            return CODEC;
        }
    }

    /**
     * Supplies a value from a normal distribution, clamped to a range.
     *
     * @param mean      the center of the distribution
     * @param deviation the standard deviation
     * @param min       the lowest value
     * @param max       the highest value, must not be less than {@code min}
     */
    record ClampedNormal(float mean, float deviation, float min, float max) implements FloatProvider {
        public static final StructCodec<ClampedNormal> CODEC = StructCodec.struct(
                "mean", Codec.FLOAT, ClampedNormal::mean,
                "deviation", Codec.FLOAT, ClampedNormal::deviation,
                "min", Codec.FLOAT, ClampedNormal::min,
                "max", Codec.FLOAT, ClampedNormal::max,
                ClampedNormal::new);

        public ClampedNormal {
            Check.argCondition(max < min, "Max must not be less than min");
        }

        @Override
        public float sample(Random random) {
            return Math.clamp(mean + (float) random.nextGaussian() * deviation, min, max);
        }

        @Override
        public StructCodec<ClampedNormal> codec() {
            return CODEC;
        }
    }

    /**
     * Supplies a value from a trapezoid distribution, flat across the middle of the range.
     *
     * @param min     the lowest value
     * @param max     the highest value, must not be less than {@code min}
     * @param plateau the width of the flat middle, at most the width of the range
     */
    record Trapezoid(float min, float max, float plateau) implements FloatProvider {
        public static final StructCodec<Trapezoid> CODEC = StructCodec.struct(
                "min", Codec.FLOAT, Trapezoid::min,
                "max", Codec.FLOAT, Trapezoid::max,
                "plateau", Codec.FLOAT, Trapezoid::plateau,
                Trapezoid::new);

        public Trapezoid {
            Check.argCondition(max < min, "Max must not be less than min");
            Check.argCondition(plateau > max - min, "Plateau must not be wider than the range");
        }

        @Override
        public float sample(Random random) {
            float range = max - min;
            float plateauStart = (range - plateau) / 2f;
            float plateauEnd = range - plateauStart;
            return min + random.nextFloat() * plateauEnd + random.nextFloat() * plateauStart;
        }

        @Override
        public StructCodec<Trapezoid> codec() {
            return CODEC;
        }
    }

    float sample(Random random);

    StructCodec<? extends FloatProvider> codec();
}
