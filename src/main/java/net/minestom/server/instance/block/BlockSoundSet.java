package net.minestom.server.instance.block;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.registry.BuiltinRegistries;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * The sounds a block plays when it is broken, stepped on, placed, hit, or fallen on.
 */
public sealed interface BlockSoundSet extends BlockSoundSets permits BlockSoundSetImpl {
    Codec<BlockSoundSet> REGISTRY_CODEC = StructCodec.struct(
            "volume", Codec.FLOAT.optional(1f), BlockSoundSet::volume,
            "pitch", Codec.FLOAT.optional(1f), BlockSoundSet::pitch,
            "break_sound", SoundEvent.CODEC.optional(), BlockSoundSet::breakSound,
            "step_sound", SoundEvent.CODEC.optional(), BlockSoundSet::stepSound,
            "place_sound", SoundEvent.CODEC.optional(), BlockSoundSet::placeSound,
            "hit_sound", SoundEvent.CODEC.optional(), BlockSoundSet::hitSound,
            "fall_sound", SoundEvent.CODEC.optional(), BlockSoundSet::fallSound,
            BlockSoundSet::create);

    Codec<RegistryKey<BlockSoundSet>> CODEC = RegistryKey.codec(Registries::blockSoundSet);

    /**
     * Creates a block sound set.
     *
     * @param volume     the relative volume of every sound, between 0.00001 and 10
     * @param pitch      the relative pitch of every sound, between 0.00001 and 2
     * @param breakSound the sound played when the block is broken, or null for none
     * @param stepSound  the sound played when an entity walks on the block, or null for none
     * @param placeSound the sound played when the block is placed, or null for none
     * @param hitSound   the sound played while the block is being mined, or null for none
     * @param fallSound  the sound played when an entity falls onto the block, or null for none
     * @return the block sound set
     * @throws IllegalArgumentException if the volume or pitch is out of bounds
     */
    static BlockSoundSet create(
            float volume, float pitch,
            @Nullable SoundEvent breakSound,
            @Nullable SoundEvent stepSound,
            @Nullable SoundEvent placeSound,
            @Nullable SoundEvent hitSound,
            @Nullable SoundEvent fallSound
    ) {
        return new BlockSoundSetImpl(volume, pitch, breakSound, stepSound, placeSound, hitSound, fallSound);
    }

    /**
     * Creates a builder for a block sound set. The volume and pitch start at 1, and every sound starts as none.
     *
     * @return the builder
     */
    static Builder builder() {
        return new Builder();
    }

    /**
     * Creates a new registry for block sound sets, loading the vanilla sound sets.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<BlockSoundSet> createDefaultRegistry() {
        return DynamicRegistry.create(BuiltinRegistries.BLOCK_SOUND_SET, REGISTRY_CODEC);
    }

    float volume();

    float pitch();

    @Nullable SoundEvent breakSound();

    @Nullable SoundEvent stepSound();

    @Nullable SoundEvent placeSound();

    @Nullable SoundEvent hitSound();

    @Nullable SoundEvent fallSound();

    final class Builder {
        private float volume = 1f;
        private float pitch = 1f;
        private @Nullable SoundEvent breakSound;
        private @Nullable SoundEvent stepSound;
        private @Nullable SoundEvent placeSound;
        private @Nullable SoundEvent hitSound;
        private @Nullable SoundEvent fallSound;

        private Builder() {
        }

        public Builder volume(float volume) {
            this.volume = volume;
            return this;
        }

        public Builder pitch(float pitch) {
            this.pitch = pitch;
            return this;
        }

        public Builder breakSound(@Nullable SoundEvent breakSound) {
            this.breakSound = breakSound;
            return this;
        }

        public Builder stepSound(@Nullable SoundEvent stepSound) {
            this.stepSound = stepSound;
            return this;
        }

        public Builder placeSound(@Nullable SoundEvent placeSound) {
            this.placeSound = placeSound;
            return this;
        }

        public Builder hitSound(@Nullable SoundEvent hitSound) {
            this.hitSound = hitSound;
            return this;
        }

        public Builder fallSound(@Nullable SoundEvent fallSound) {
            this.fallSound = fallSound;
            return this;
        }

        /**
         * Creates the block sound set.
         *
         * @return the block sound set
         * @throws IllegalArgumentException if the volume or pitch is out of the bounds that {@link #create} accepts
         */
        public BlockSoundSet build() {
            return new BlockSoundSetImpl(volume, pitch, breakSound, stepSound, placeSound, hitSound, fallSound);
        }
    }
}
