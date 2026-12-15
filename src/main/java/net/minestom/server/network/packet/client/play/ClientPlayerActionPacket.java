package net.minestom.server.network.packet.client.play;

import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.client.ClientPacket;

import static net.minestom.server.network.NetworkBuffer.BLOCK_POSITION;
import static net.minestom.server.network.NetworkBuffer.BYTE;
import static net.minestom.server.network.NetworkBuffer.VAR_INT;

public record ClientPlayerActionPacket(
        Status status, Point blockPosition,
        BlockFace blockFace, int sequence
) implements ClientPacket.Play {
    public static final NetworkBuffer.Type<ClientPlayerActionPacket> SERIALIZER = NetworkBufferTemplate.template(
            NetworkBuffer.Enum(Status.class), ClientPlayerActionPacket::status,
            BLOCK_POSITION, ClientPlayerActionPacket::blockPosition,
            BYTE.transform(aByte -> BlockFace.values()[aByte], blockFace1 -> (byte) blockFace1.ordinal()), ClientPlayerActionPacket::blockFace,
            VAR_INT, ClientPlayerActionPacket::sequence,
            ClientPlayerActionPacket::new);

    public enum Status {
        STARTED_DIGGING,
        CHANGED_DIGGING_DIRECTION,
        CANCELLED_DIGGING,
        FINISHED_DIGGING,
        DROP_ITEM_STACK,
        DROP_ITEM,
        UPDATE_ITEM_STATE,
        CANCEL_USE_ITEM,
        SWAP_ITEM_HAND,
        STAB,
    }
}
