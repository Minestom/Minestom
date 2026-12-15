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

public sealed interface PigSoundVariant extends PigSoundVariants permits PigSoundVariantImpl {
    NetworkBuffer.Type<RegistryKey<PigSoundVariant>> NETWORK_TYPE = RegistryKey.networkType(Registries::pigSoundVariant);
    Codec<RegistryKey<PigSoundVariant>> CODEC = RegistryKey.codec(Registries::pigSoundVariant);

    Codec<PigSoundVariant> REGISTRY_CODEC = StructCodec.struct(
            "adult_sounds", PigSoundSet.CODEC, PigSoundVariant::adultSounds,
            "baby_sounds", PigSoundSet.CODEC, PigSoundVariant::babySounds,
            PigSoundVariant::create);

    /**
     * Creates a new instance of the "minecraft:pig_sound_variant" registry containing the vanilla contents.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<PigSoundVariant> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.PIG_SOUND_VARIANT, REGISTRY_CODEC);
    }

    static PigSoundVariant create(
            PigSoundSet adultSounds,
            PigSoundSet babySounds
    ) {
        return new PigSoundVariantImpl(
                adultSounds,
                babySounds
        );
    }

    PigSoundSet adultSounds();

    PigSoundSet babySounds();

    sealed interface PigSoundSet permits PigSoundVariantImpl.PigSoundSetImpl {
        Codec<PigSoundSet> CODEC = StructCodec.struct(
                "ambient_sound", SoundEvent.CODEC.optional(), PigSoundSet::ambientSound,
                "hurt_sound", SoundEvent.CODEC.optional(), PigSoundSet::hurtSound,
                "death_sound", SoundEvent.CODEC.optional(), PigSoundSet::deathSound,
                "step_sound", SoundEvent.CODEC.optional(), PigSoundSet::stepSound,
                "eat_sound", SoundEvent.CODEC.optional(), PigSoundSet::eatSound,
                PigSoundSet::create);

        static PigSoundSet create(
                @Nullable SoundEvent ambientSound,
                @Nullable SoundEvent hurtSound,
                @Nullable SoundEvent deathSound,
                @Nullable SoundEvent stepSound,
                @Nullable SoundEvent eatSound
        ) {
            return new PigSoundVariantImpl.PigSoundSetImpl(
                    ambientSound,
                    hurtSound,
                    deathSound,
                    stepSound,
                    eatSound
            );
        }

        static PigSoundVariant.Builder builder() {
            return new PigSoundVariant.Builder();
        }

        @Nullable SoundEvent ambientSound();

        @Nullable SoundEvent hurtSound();

        @Nullable SoundEvent deathSound();

        @Nullable SoundEvent stepSound();

        @Nullable SoundEvent eatSound();

        final class Builder {
            private @Nullable SoundEvent ambientSound;
            private @Nullable SoundEvent deathSound;
            private @Nullable SoundEvent hurtSound;
            private @Nullable SoundEvent stepSound;
            private @Nullable SoundEvent eatSound;

            public PigSoundSet.Builder ambientSound(@Nullable SoundEvent ambientSound) {
                this.ambientSound = ambientSound;
                return this;
            }

            public PigSoundSet.Builder hurtSound(@Nullable SoundEvent hurtSound) {
                this.hurtSound = hurtSound;
                return this;
            }

            public PigSoundSet.Builder deathSound(@Nullable SoundEvent deathSound) {
                this.deathSound = deathSound;
                return this;
            }

            public PigSoundSet.Builder stepSound(@Nullable SoundEvent stepSound) {
                this.stepSound = stepSound;
                return this;
            }

            public PigSoundSet.Builder eatSound(@Nullable SoundEvent eatSound) {
                this.eatSound = eatSound;
                return this;
            }

            public PigSoundSet build() {
                return new PigSoundVariantImpl.PigSoundSetImpl(
                        ambientSound,
                        hurtSound,
                        deathSound,
                        stepSound,
                        eatSound
                );
            }
        }
    }

    static Builder builder() {
        return new Builder();
    }

    final class Builder {
        private @UnknownNullability PigSoundSet adultSounds;
        private @UnknownNullability PigSoundSet babySounds;

        public Builder adultSounds(PigSoundSet adultSounds) {
            this.adultSounds = Objects.requireNonNull(adultSounds, "adultSounds");
            return this;
        }

        public Builder babySounds(PigSoundSet babySounds) {
            this.babySounds = Objects.requireNonNull(babySounds, "babySounds");
            return this;
        }

        public PigSoundVariant build() {
            return new PigSoundVariantImpl(
                    adultSounds,
                    babySounds
            );
        }
    }

}
