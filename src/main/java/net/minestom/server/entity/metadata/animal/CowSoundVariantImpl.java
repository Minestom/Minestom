package net.minestom.server.entity.metadata.animal;

import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

record CowSoundVariantImpl(
        CowSoundVariant.CowSoundSet adultSounds
//        CowSoundVariant.CowSoundSet babySounds
) implements CowSoundVariant {

    public CowSoundVariantImpl {
        Objects.requireNonNull(adultSounds, "adultSounds");
//        Objects.requireNonNull(babySounds, "babySounds");
    }

    record CowSoundSetImpl(
            @Nullable SoundEvent ambientSound,
            @Nullable SoundEvent hurtSound,
            @Nullable SoundEvent deathSound,
            @Nullable SoundEvent stepSound
    ) implements CowSoundVariant.CowSoundSet {
    }

}