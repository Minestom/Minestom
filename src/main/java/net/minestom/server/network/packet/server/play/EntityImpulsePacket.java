package net.minestom.server.network.packet.server.play;

import net.minestom.server.coordinate.Vec;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;

/**
 * Adds to the velocity of an entity on the client. {@link EntityVelocityPacket} replaces the velocity instead.
 *
 * @param entityId the id of the entity
 * @param impulse  the velocity to add, in blocks per tick
 */
public record EntityImpulsePacket(int entityId, Vec impulse) implements ServerPacket.Play {
    public static final NetworkBuffer.Type<EntityImpulsePacket> SERIALIZER = NetworkBufferTemplate.template(
            NetworkBuffer.VAR_INT, EntityImpulsePacket::entityId,
            NetworkBuffer.LP_VECTOR3, EntityImpulsePacket::impulse,
            EntityImpulsePacket::new);
}
