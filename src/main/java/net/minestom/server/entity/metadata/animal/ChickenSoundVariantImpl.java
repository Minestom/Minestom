package net.minestom.server.entity.metadata.animal;

import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

record ChickenSoundVariantImpl(
        ChickenSoundVariant.ChickenSoundSet adultSounds,
        ChickenSoundVariant.ChickenSoundSet babySounds
) implements ChickenSoundVariant {

    public ChickenSoundVariantImpl {
        Objects.requireNonNull(adultSounds, "adultSounds");
        Objects.requireNonNull(babySounds, "babySounds");
    }

    record ChickenSoundSetImpl(
            @Nullable SoundEvent ambientSound,
            @Nullable SoundEvent hurtSound,
            @Nullable SoundEvent deathSound,
            @Nullable SoundEvent stepSound
    ) implements ChickenSoundVariant.ChickenSoundSet {
    }

}
