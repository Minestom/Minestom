package net.minestom.server.entity.metadata.animal.tameable;

import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

record WolfSoundVariantImpl(
        WolfSoundVariant.WolfSoundSet adultSounds,
        WolfSoundVariant.WolfSoundSet babySounds
) implements WolfSoundVariant {

    public WolfSoundVariantImpl {
        Objects.requireNonNull(adultSounds, "adultSounds");
        Objects.requireNonNull(babySounds, "babySounds");
    }

    record WolfSoundSetImpl(
            @Nullable SoundEvent ambientSound,
            @Nullable SoundEvent deathSound,
            @Nullable SoundEvent growlSound,
            @Nullable SoundEvent hurtSound,
            @Nullable SoundEvent pantSound,
            @Nullable SoundEvent whineSound,
            @Nullable SoundEvent stepSound
    ) implements WolfSoundVariant.WolfSoundSet {
    }

}
