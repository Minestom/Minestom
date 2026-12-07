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

/**
 * Sounds used by the cow, set with {@link net.minestom.server.component.DataComponents#COW_SOUND_VARIANT}
 * currently {@link #adultSounds()} are shared between baby and adult. This is expected to change in a future release.
 */
public sealed interface CowSoundVariant extends CowSoundVariants permits CowSoundVariantImpl {
    NetworkBuffer.Type<RegistryKey<CowSoundVariant>> NETWORK_TYPE = RegistryKey.networkType(Registries::cowSoundVariant);
    Codec<RegistryKey<CowSoundVariant>> CODEC = RegistryKey.codec(Registries::cowSoundVariant);

    Codec<CowSoundVariant> REGISTRY_CODEC = StructCodec.struct(
            StructCodec.INLINE, CowSoundSet.CODEC, CowSoundVariant::adultSounds,
            CowSoundVariant::create);

    /**
     * Creates a new instance of the "minecraft:cow_sound_variant" registry containing the vanilla contents.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<CowSoundVariant> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.COW_SOUND_VARIANT, REGISTRY_CODEC);
    }

    static CowSoundVariant create(
            CowSoundSet adultSounds
    ) {
        return new CowSoundVariantImpl(
                adultSounds
        );
    }

    CowSoundSet adultSounds();

    sealed interface CowSoundSet permits CowSoundVariantImpl.CowSoundSetImpl {
        Codec<CowSoundSet> CODEC = StructCodec.struct(
                "ambient_sound", SoundEvent.CODEC.optional(), CowSoundSet::ambientSound,
                "hurt_sound", SoundEvent.CODEC.optional(), CowSoundSet::hurtSound,
                "death_sound", SoundEvent.CODEC.optional(), CowSoundSet::deathSound,
                "step_sound", SoundEvent.CODEC.optional(), CowSoundSet::stepSound,
                CowSoundSet::create);

        static CowSoundSet create(
                @Nullable SoundEvent ambientSound,
                @Nullable SoundEvent hurtSound,
                @Nullable SoundEvent deathSound,
                @Nullable SoundEvent stepSound
        ) {
            return new CowSoundVariantImpl.CowSoundSetImpl(
                    ambientSound,
                    hurtSound,
                    deathSound,
                    stepSound
            );
        }

        static CowSoundVariant.Builder builder() {
            return new CowSoundVariant.Builder();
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

            public CowSoundSet.Builder ambientSound(@Nullable SoundEvent ambientSound) {
                this.ambientSound = ambientSound;
                return this;
            }

            public CowSoundSet.Builder hurtSound(@Nullable SoundEvent hurtSound) {
                this.hurtSound = hurtSound;
                return this;
            }

            public CowSoundSet.Builder deathSound(@Nullable SoundEvent deathSound) {
                this.deathSound = deathSound;
                return this;
            }

            public CowSoundSet.Builder stepSound(@Nullable SoundEvent stepSound) {
                this.stepSound = stepSound;
                return this;
            }

            public CowSoundSet build() {
                return new CowSoundVariantImpl.CowSoundSetImpl(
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
        private @UnknownNullability CowSoundSet adultSounds;

        public Builder adultSounds(CowSoundSet adultSounds) {
            this.adultSounds = Objects.requireNonNull(adultSounds, "adultSounds");
            return this;
        }

        public CowSoundVariant build() {
            return new CowSoundVariantImpl(
                    adultSounds
            );
        }
    }

}
