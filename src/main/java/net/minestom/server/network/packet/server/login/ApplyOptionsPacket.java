package net.minestom.server.network.packet.server.login;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;
import org.intellij.lang.annotations.MagicConstant;

import static net.minestom.server.network.NetworkBuffer.BYTE;

/**
 * Asks the client to enable connection options before the login finishes.
 * The client enables them for incoming data, answers with
 * {@link net.minestom.server.network.packet.client.login.ClientOptionsAppliedPacket}, then enables them for outgoing data.
 *
 * @param options the options to enable, a combination of {@link #OPTION_ENCRYPTION} and {@link #OPTION_COMPRESSION}
 */
public record ApplyOptionsPacket(
        @MagicConstant(flags = {OPTION_ENCRYPTION, OPTION_COMPRESSION}) byte options
) implements ServerPacket.Login {
    public static final byte OPTION_ENCRYPTION = 0x01;
    public static final byte OPTION_COMPRESSION = 0x02;

    public static final NetworkBuffer.Type<ApplyOptionsPacket> SERIALIZER = NetworkBufferTemplate.template(
            BYTE, ApplyOptionsPacket::options,
            ApplyOptionsPacket::new);
}
