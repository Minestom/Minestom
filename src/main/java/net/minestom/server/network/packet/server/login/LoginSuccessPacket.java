package net.minestom.server.network.packet.server.login;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.player.GameProfile;
import org.intellij.lang.annotations.MagicConstant;

import java.util.UUID;

/**
 * Finishes the login and switches the connection to the configuration state.
 *
 * @param gameProfile the profile of the player
 * @param sessionId   the telemetry session id
 * @param options     the connection options the client enables after this packet,
 *                    a combination of {@link ApplyOptionsPacket#OPTION_ENCRYPTION} and {@link ApplyOptionsPacket#OPTION_COMPRESSION}
 */
public record LoginSuccessPacket(
        GameProfile gameProfile, UUID sessionId,
        @MagicConstant(flags = {ApplyOptionsPacket.OPTION_ENCRYPTION, ApplyOptionsPacket.OPTION_COMPRESSION}) byte options
) implements ServerPacket.Login {
    public static final NetworkBuffer.Type<LoginSuccessPacket> SERIALIZER = NetworkBufferTemplate.template(
            GameProfile.SERIALIZER, LoginSuccessPacket::gameProfile,
            NetworkBuffer.UUID, LoginSuccessPacket::sessionId,
            NetworkBuffer.BYTE, LoginSuccessPacket::options,
            LoginSuccessPacket::new);
}
