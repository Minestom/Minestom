package net.minestom.server.instance.block;

import net.minestom.server.sound.SoundEvent;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.Nullable;

record BlockSoundSetImpl(
        float volume, float pitch,
        @Nullable SoundEvent breakSound,
        @Nullable SoundEvent stepSound,
        @Nullable SoundEvent placeSound,
        @Nullable SoundEvent hitSound,
        @Nullable SoundEvent fallSound
) implements BlockSoundSet {
    private static final float MIN_VALUE = 1.0E-5f;
    private static final float MAX_VOLUME = 10f;
    private static final float MAX_PITCH = 2f;

    BlockSoundSetImpl {
        Check.argCondition(volume < MIN_VALUE || volume > MAX_VOLUME, "Volume must be between {0} and {1}", MIN_VALUE, MAX_VOLUME);
        Check.argCondition(pitch < MIN_VALUE || pitch > MAX_PITCH, "Pitch must be between {0} and {1}", MIN_VALUE, MAX_PITCH);
    }
}
