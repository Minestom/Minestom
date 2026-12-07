package net.minestom.server.entity.metadata.animal;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.registry.BuiltinRegistries;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnknownNullability;

import java.util.Objects;

public sealed interface ChickenSoundVariant extends ChickenSoundVariants permits ChickenSoundVariantImpl {
    NetworkBuffer.Type<RegistryKey<ChickenSoundVariant>> NETWORK_TYPE = RegistryKey.networkType(Registries::chickenSoundVariant);
    Codec<RegistryKey<ChickenSoundVariant>> CODEC = RegistryKey.codec(Registries::chickenSoundVariant);

    Codec<ChickenSoundVariant> REGISTRY_CODEC = StructCodec.struct(
            "adult_sounds", ChickenSoundSet.CODEC, ChickenSoundVariant::adultSounds,
            "baby_sounds", ChickenSoundSet.CODEC, ChickenSoundVariant::babySounds,
            ChickenSoundVariant::create);

    /**
     * Creates a new instance of the "minecraft:chicken_sound_variant" registry containing the vanilla contents.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<ChickenSoundVariant> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.CHICKEN_SOUND_VARIANT, REGISTRY_CODEC);
    }

    static ChickenSoundVariant create(
            ChickenSoundSet adultSounds,
            ChickenSoundSet babySounds
    ) {
        return new ChickenSoundVariantImpl(
                adultSounds,
                babySounds
        );
    }

    ChickenSoundSet adultSounds();

    ChickenSoundSet babySounds();

    sealed interface ChickenSoundSet permits ChickenSoundVariantImpl.ChickenSoundSetImpl {
        Codec<ChickenSoundSet> CODEC = StructCodec.struct(
                "ambient_sound", SoundEvent.CODEC.optional(), ChickenSoundSet::ambientSound,
                "hurt_sound", SoundEvent.CODEC.optional(), ChickenSoundSet::hurtSound,
                "death_sound", SoundEvent.CODEC.optional(), ChickenSoundSet::deathSound,
                "step_sound", SoundEvent.CODEC.optional(), ChickenSoundSet::stepSound,
                ChickenSoundSet::create);

        static ChickenSoundSet create(
                @Nullable SoundEvent ambientSound,
                @Nullable SoundEvent hurtSound,
                @Nullable SoundEvent deathSound,
                @Nullable SoundEvent stepSound
        ) {
            return new ChickenSoundVariantImpl.ChickenSoundSetImpl(
                    ambientSound,
                    hurtSound,
                    deathSound,
                    stepSound
            );
        }

        static ChickenSoundVariant.Builder builder() {
            return new ChickenSoundVariant.Builder();
        }

        @Nullable SoundEvent ambientSound();

        @Nullable SoundEvent hurtSound();

        @Nullable SoundEvent deathSound();

        @Nullable SoundEvent stepSound();

        final class Builder {
            private @Nullable SoundEvent ambientSound;
            private @Nullable SoundEvent deathSound;
            private @Nullable SoundEvent hurtSound;
            private @Nullable SoundEvent stepSound;

            public ChickenSoundSet.Builder ambientSound(@Nullable SoundEvent ambientSound) {
                this.ambientSound = ambientSound;
                return this;
            }

            public ChickenSoundSet.Builder hurtSound(@Nullable SoundEvent hurtSound) {
                this.hurtSound = hurtSound;
                return this;
            }

            public ChickenSoundSet.Builder deathSound(@Nullable SoundEvent deathSound) {
                this.deathSound = deathSound;
                return this;
            }

            public ChickenSoundSet.Builder stepSound(@Nullable SoundEvent stepSound) {
                this.stepSound = stepSound;
                return this;
            }

            public ChickenSoundSet build() {
                return new ChickenSoundVariantImpl.ChickenSoundSetImpl(
                        ambientSound,
                        hurtSound,
                        deathSound,
                        stepSound
                );
            }
        }
    }

    static Builder builder() {
        return new Builder();
    }

    final class Builder {
        private @UnknownNullability ChickenSoundSet adultSounds;
        private @UnknownNullability ChickenSoundSet babySounds;

        public Builder adultSounds(ChickenSoundSet adultSounds) {
            this.adultSounds = Objects.requireNonNull(adultSounds, "adultSounds");
            return this;
        }

        public Builder babySounds(ChickenSoundSet babySounds) {
            this.babySounds = Objects.requireNonNull(babySounds, "babySounds");
            return this;
        }

        public ChickenSoundVariant build() {
            return new ChickenSoundVariantImpl(
                    adultSounds,
                    babySounds
            );
        }
    }

}
