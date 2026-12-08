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

public sealed interface CatSoundVariant extends CatSoundVariants permits CatSoundVariantImpl {
    NetworkBuffer.Type<RegistryKey<CatSoundVariant>> NETWORK_TYPE = RegistryKey.networkType(Registries::catSoundVariant);
    Codec<RegistryKey<CatSoundVariant>> CODEC = RegistryKey.codec(Registries::catSoundVariant);

    Codec<CatSoundVariant> REGISTRY_CODEC = StructCodec.struct(
            "adult_sounds", CatSoundSet.CODEC, CatSoundVariant::adultSounds,
            "baby_sounds", CatSoundSet.CODEC, CatSoundVariant::babySounds,
            CatSoundVariant::create);

    /**
     * Creates a new instance of the "minecraft:cat_sound_variant" registry containing the vanilla contents.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<CatSoundVariant> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.CAT_SOUND_VARIANT, REGISTRY_CODEC);
    }

    static CatSoundVariant create(
            CatSoundSet adultSounds,
            CatSoundSet babySounds
    ) {
        return new CatSoundVariantImpl(
                adultSounds,
                babySounds
        );
    }

    static Builder builder() {
        return new Builder();
    }

    CatSoundSet adultSounds();

    CatSoundSet babySounds();

    sealed interface CatSoundSet permits CatSoundVariantImpl.CatSoundSetImpl {
        Codec<CatSoundSet> CODEC = StructCodec.struct(
                "ambient_sound", SoundEvent.CODEC.optional(), CatSoundSet::ambientSound,
                "stray_ambient_sound", SoundEvent.CODEC.optional(), CatSoundSet::deathSound,
                "hiss_sound", SoundEvent.CODEC.optional(), CatSoundSet::hissSound,
                "hurt_sound", SoundEvent.CODEC.optional(), CatSoundSet::hurtSound,
                "death_sound", SoundEvent.CODEC.optional(), CatSoundSet::deathSound,
                "eat_sound", SoundEvent.CODEC.optional(), CatSoundSet::eatSound,
                "beg_for_food_sound", SoundEvent.CODEC.optional(), CatSoundSet::begForFoodSound,
                "purr_sound", SoundEvent.CODEC.optional(), CatSoundSet::purrSound,
                "purreow_sound", SoundEvent.CODEC.optional(), CatSoundSet::purreowSound,
                CatSoundSet::create);

        static CatSoundSet create(
                @Nullable SoundEvent ambientSound,
                @Nullable SoundEvent strayAmbientSound,
                @Nullable SoundEvent hissSound,
                @Nullable SoundEvent hurtSound,
                @Nullable SoundEvent deathSound,
                @Nullable SoundEvent eatSound,
                @Nullable SoundEvent begForFoodSound,
                @Nullable SoundEvent purrSound,
                @Nullable SoundEvent purreowSound
        ) {
            return new CatSoundVariantImpl.CatSoundSetImpl(
                    ambientSound,
                    strayAmbientSound,
                    hissSound,
                    hurtSound,
                    deathSound,
                    eatSound,
                    begForFoodSound,
                    purrSound,
                    purreowSound
            );
        }

        static CatSoundVariant.Builder builder() {
            return new CatSoundVariant.Builder();
        }

        @Nullable SoundEvent ambientSound();

        @Nullable SoundEvent strayAmbientSound();

        @Nullable SoundEvent hissSound();

        @Nullable SoundEvent hurtSound();

        @Nullable SoundEvent deathSound();

        @Nullable SoundEvent eatSound();

        @Nullable SoundEvent begForFoodSound();

        @Nullable SoundEvent purrSound();

        @Nullable SoundEvent purreowSound();

        final class Builder {
            private @Nullable SoundEvent ambientSound;
            private @Nullable SoundEvent strayAmbientSound;
            private @Nullable SoundEvent hissSound;
            private @Nullable SoundEvent hurtSound;
            private @Nullable SoundEvent deathSound;
            private @Nullable SoundEvent eatSound;
            private @Nullable SoundEvent begForFoodSound;
            private @Nullable SoundEvent purrSound;
            private @Nullable SoundEvent purreowSound;

            public CatSoundSet.Builder ambientSound(@Nullable SoundEvent ambientSound) {
                this.ambientSound = ambientSound;
                return this;
            }

            public CatSoundSet.Builder strayAmbientSound(@Nullable SoundEvent strayAmbientSound) {
                this.strayAmbientSound = strayAmbientSound;
                return this;
            }

            public CatSoundSet.Builder hissSound(@Nullable SoundEvent hissSound) {
                this.hissSound = hissSound;
                return this;
            }

            public CatSoundSet.Builder hurtSound(@Nullable SoundEvent hurtSound) {
                this.hurtSound = hurtSound;
                return this;
            }

            public CatSoundSet.Builder deathSound(@Nullable SoundEvent deathSound) {
                this.deathSound = deathSound;
                return this;
            }

            public CatSoundSet.Builder eatSound(@Nullable SoundEvent eatSound) {
                this.eatSound = eatSound;
                return this;
            }

            public CatSoundSet.Builder begForFoodSound(@Nullable SoundEvent begForFoodSound) {
                this.begForFoodSound = begForFoodSound;
                return this;
            }

            public CatSoundSet.Builder purrSound(@Nullable SoundEvent purrSound) {
                this.purrSound = purrSound;
                return this;
            }

            public CatSoundSet.Builder purreowSound(@Nullable SoundEvent purreowSound) {
                this.purreowSound = purreowSound;
                return this;
            }

            public CatSoundSet build() {
                return new CatSoundVariantImpl.CatSoundSetImpl(
                        ambientSound,
                        strayAmbientSound,
                        hissSound,
                        hurtSound,
                        deathSound,
                        eatSound,
                        begForFoodSound,
                        purrSound,
                        purreowSound
                );
            }
        }
    }

    final class Builder {
        private @UnknownNullability CatSoundSet adultSounds;
        private @UnknownNullability CatSoundSet babySounds;

        public Builder adultSounds(CatSoundSet adultSounds) {
            this.adultSounds = Objects.requireNonNull(adultSounds, "adultSounds");
            return this;
        }

        public Builder babySounds(CatSoundSet babySounds) {
            this.babySounds = Objects.requireNonNull(babySounds, "babySounds");
            return this;
        }

        public CatSoundVariant build() {
            return new CatSoundVariantImpl(
                    adultSounds,
                    babySounds
            );
        }
    }

}
