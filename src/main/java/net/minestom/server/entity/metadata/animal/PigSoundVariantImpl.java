package net.minestom.server.entity.metadata.animal;

import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

record PigSoundVariantImpl(
        PigSoundVariant.PigSoundSet adultSounds,
        PigSoundVariant.PigSoundSet babySounds
) implements PigSoundVariant {

    public PigSoundVariantImpl {
        Objects.requireNonNull(adultSounds, "adultSounds");
        Objects.requireNonNull(babySounds, "babySounds");
    }

    record PigSoundSetImpl(
            @Nullable SoundEvent ambientSound,
            @Nullable SoundEvent hurtSound,
            @Nullable SoundEvent deathSound,
            @Nullable SoundEvent stepSound,
            @Nullable SoundEvent eatSound
    ) implements PigSoundVariant.PigSoundSet {
    }

}
