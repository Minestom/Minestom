package net.minestom.server.entity.metadata.animal.tameable;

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

public sealed interface WolfSoundVariant extends WolfSoundVariants permits WolfSoundVariantImpl {
    NetworkBuffer.Type<RegistryKey<WolfSoundVariant>> NETWORK_TYPE = RegistryKey.networkType(Registries::wolfSoundVariant);
    Codec<RegistryKey<WolfSoundVariant>> CODEC = RegistryKey.codec(Registries::wolfSoundVariant);

    Codec<WolfSoundVariant> REGISTRY_CODEC = StructCodec.struct(
            "adult_sounds", WolfSoundSet.CODEC, WolfSoundVariant::adultSounds,
            "baby_sounds", WolfSoundSet.CODEC, WolfSoundVariant::babySounds,
            WolfSoundVariant::create);

    /**
     * Creates a new instance of the "minecraft:wolf_sound_variant" registry containing the vanilla contents.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<WolfSoundVariant> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.WOLF_SOUND_VARIANT, REGISTRY_CODEC);
    }

    static WolfSoundVariant create(
            WolfSoundSet adultSounds,
            WolfSoundSet babySounds
    ) {
        return new WolfSoundVariantImpl(
                adultSounds,
                babySounds
        );
    }

    WolfSoundSet adultSounds();

    WolfSoundSet babySounds();

    sealed interface WolfSoundSet permits WolfSoundVariantImpl.WolfSoundSetImpl {
        Codec<WolfSoundSet> CODEC = StructCodec.struct(
                "ambient_sound", SoundEvent.CODEC.optional(), WolfSoundSet::ambientSound,
                "death_sound", SoundEvent.CODEC.optional(), WolfSoundSet::deathSound,
                "growl_sound", SoundEvent.CODEC.optional(), WolfSoundSet::growlSound,
                "hurt_sound", SoundEvent.CODEC.optional(), WolfSoundSet::hurtSound,
                "pant_sound", SoundEvent.CODEC.optional(), WolfSoundSet::pantSound,
                "whine_sound", SoundEvent.CODEC.optional(), WolfSoundSet::whineSound,
                "step_sound", SoundEvent.CODEC.optional(), WolfSoundSet::stepSound,
                WolfSoundSet::create);

        static WolfSoundSet create(
                @Nullable SoundEvent ambientSound,
                @Nullable SoundEvent deathSound,
                @Nullable SoundEvent growlSound,
                @Nullable SoundEvent hurtSound,
                @Nullable SoundEvent pantSound,
                @Nullable SoundEvent whineSound,
                @Nullable SoundEvent stepSound
        ) {
            return new WolfSoundVariantImpl.WolfSoundSetImpl(
                    ambientSound,
                    deathSound,
                    growlSound,
                    hurtSound,
                    pantSound,
                    whineSound,
                    stepSound
            );
        }

        static WolfSoundVariant.Builder builder() {
            return new WolfSoundVariant.Builder();
        }

        @Nullable SoundEvent ambientSound();

        @Nullable SoundEvent deathSound();

        @Nullable SoundEvent growlSound();

        @Nullable SoundEvent hurtSound();

        @Nullable SoundEvent pantSound();

        @Nullable SoundEvent whineSound();

        @Nullable SoundEvent stepSound();

        final class Builder {
            private @Nullable SoundEvent ambientSound;
            private @Nullable SoundEvent deathSound;
            private @Nullable SoundEvent growlSound;
            private @Nullable SoundEvent hurtSound;
            private @Nullable SoundEvent pantSound;
            private @Nullable SoundEvent whineSound;
            private @Nullable SoundEvent stepSound;

            public WolfSoundSet.Builder ambientSound(@Nullable SoundEvent ambientSound) {
                this.ambientSound = ambientSound;
                return this;
            }

            public WolfSoundSet.Builder deathSound(@Nullable SoundEvent deathSound) {
                this.deathSound = deathSound;
                return this;
            }

            public WolfSoundSet.Builder growlSound(@Nullable SoundEvent growlSound) {
                this.growlSound = growlSound;
                return this;
            }

            public WolfSoundSet.Builder hurtSound(@Nullable SoundEvent hurtSound) {
                this.hurtSound = hurtSound;
                return this;
            }

            public WolfSoundSet.Builder pantSound(@Nullable SoundEvent pantSound) {
                this.pantSound = pantSound;
                return this;
            }

            public WolfSoundSet.Builder whineSound(@Nullable SoundEvent whineSound) {
                this.whineSound = whineSound;
                return this;
            }

            public WolfSoundSet.Builder stepSound(@Nullable SoundEvent stepSound) {
                this.stepSound = stepSound;
                return this;
            }

            public WolfSoundSet build() {
                return new WolfSoundVariantImpl.WolfSoundSetImpl(
                        ambientSound,
                        deathSound,
                        growlSound,
                        hurtSound,
                        pantSound,
                        whineSound,
                        stepSound
                );
            }
        }
    }

    static Builder builder() {
        return new Builder();
    }

    final class Builder {
        private @UnknownNullability WolfSoundSet adultSounds;
        private @UnknownNullability WolfSoundSet babySounds;

        public Builder adultSounds(WolfSoundSet adultSounds) {
            this.adultSounds = Objects.requireNonNull(adultSounds, "adultSounds");
            return this;
        }

        public Builder babySounds(WolfSoundSet babySounds) {
            this.babySounds = Objects.requireNonNull(babySounds, "babySounds");
            return this;
        }

        public WolfSoundVariant build() {
            return new WolfSoundVariantImpl(
                    adultSounds,
                    babySounds
            );
        }
    }

}
