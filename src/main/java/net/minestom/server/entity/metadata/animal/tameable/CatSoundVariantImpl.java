package net.minestom.server.entity.metadata.animal.tameable;

import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

record CatSoundVariantImpl(
        CatSoundVariant.CatSoundSet adultSounds,
        CatSoundVariant.CatSoundSet babySounds
) implements CatSoundVariant {

    public CatSoundVariantImpl {
        Objects.requireNonNull(adultSounds, "adultSounds");
        Objects.requireNonNull(babySounds, "babySounds");
    }

    record CatSoundSetImpl(
            @Nullable SoundEvent ambientSound,
            @Nullable SoundEvent strayAmbientSound,
            @Nullable SoundEvent hissSound,
            @Nullable SoundEvent hurtSound,
            @Nullable SoundEvent deathSound,
            @Nullable SoundEvent eatSound,
            @Nullable SoundEvent begForFoodSound,
            @Nullable SoundEvent purrSound,
            @Nullable SoundEvent purreowSound
    ) implements CatSoundVariant.CatSoundSet {
    }

}
