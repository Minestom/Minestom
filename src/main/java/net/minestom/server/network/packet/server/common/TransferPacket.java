package net.minestom.server.network.packet.server.common;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;

import java.util.Map;

/**
 * Makes the client disconnect and join another server.
 *
 * @param host       the host of the target server
 * @param port       the port of the target server
 * @param properties the properties the client appends to the address in its handshake with the target server
 */
public record TransferPacket(
        String host,
        int port,
        Map<String, String> properties
) implements ServerPacket.Configuration, ServerPacket.Play {
    public static final NetworkBuffer.Type<TransferPacket> SERIALIZER = NetworkBufferTemplate.template(
            NetworkBuffer.STRING, TransferPacket::host,
            NetworkBuffer.VAR_INT, TransferPacket::port,
            NetworkBuffer.STRING.mapValue(NetworkBuffer.STRING), TransferPacket::properties,
            TransferPacket::new);

    public TransferPacket {
        properties = Map.copyOf(properties);
    }

    public TransferPacket(String host, int port) {
        this(host, port, Map.of());
    }
}
