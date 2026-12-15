package net.minestom.server.network.packet.client.login;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.client.ClientPacket;

/**
 * Sent by the client once it enabled the options of {@link net.minestom.server.network.packet.server.login.ApplyOptionsPacket}
 * for incoming data. Everything the client sends after this packet uses the options.
 */
public record ClientOptionsAppliedPacket() implements ClientPacket.Login {
    public static final NetworkBuffer.Type<ClientOptionsAppliedPacket> SERIALIZER = NetworkBufferTemplate.template(new ClientOptionsAppliedPacket());
}
