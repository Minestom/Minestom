package net.minestom.server.item.component;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.item.ItemAnimation;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public record Consumable(
        float consumeSeconds,
        ItemAnimation animation,
        @Nullable SoundEvent sound,
        boolean hasConsumeParticles,
        List<ConsumeEffect> effects
) {
    public static final float DEFAULT_CONSUME_SECONDS = 1.6f;

    public static final NetworkBuffer.Type<Consumable> NETWORK_TYPE = NetworkBufferTemplate.template(
            NetworkBuffer.FLOAT, Consumable::consumeSeconds,
            ItemAnimation.NETWORK_TYPE, Consumable::animation,
            SoundEvent.NETWORK_TYPE.optional(), Consumable::sound,
            NetworkBuffer.BOOLEAN, Consumable::hasConsumeParticles,
            ConsumeEffect.NETWORK_TYPE.list(Short.MAX_VALUE), Consumable::effects,
            Consumable::new);
    public static final Codec<Consumable> CODEC = StructCodec.struct(
            "consume_seconds", Codec.FLOAT.optional(DEFAULT_CONSUME_SECONDS), Consumable::consumeSeconds,
            "animation", ItemAnimation.CODEC.optional(ItemAnimation.EAT), Consumable::animation,
            "sound", SoundEvent.CODEC.optional(), Consumable::sound,
            "has_consume_particles", Codec.BOOLEAN.optional(true), Consumable::hasConsumeParticles,
            "on_consume_effects", ConsumeEffect.CODEC.list().optional(List.of()), Consumable::effects,
            Consumable::new);

    public Consumable {
        effects = List.copyOf(effects);
    }

    public int consumeTicks() {
        return (int) (consumeSeconds * ServerProperties.SERVER_TICKS_PER_SECOND.get());
    }
}
