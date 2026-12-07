package net.minestom.server.network.packet.server.login;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.server.ServerPacket;

import java.util.Arrays;

import static net.minestom.server.network.NetworkBuffer.BOOLEAN;
import static net.minestom.server.network.NetworkBuffer.BYTE_ARRAY;
import static net.minestom.server.network.NetworkBuffer.LONG;
import static net.minestom.server.network.NetworkBuffer.STRING;

/**
 * Starts the session key exchange with the client.
 *
 * @param salt               the random salt mixed into the derived session keys
 * @param serverId           the name of the server in the key exchange, at most 20 characters
 * @param publicKey          the X.509 encoding of the server X25519 public key
 * @param shouldAuthenticate whether the client authenticates with Mojang before answering
 */
public record EncryptionRequestPacket(
        long salt,
        String serverId,
        byte[] publicKey,
        boolean shouldAuthenticate
) implements ServerPacket.Login {
    public static final NetworkBuffer.Type<EncryptionRequestPacket> SERIALIZER = NetworkBufferTemplate.template(
            LONG, EncryptionRequestPacket::salt,
            STRING, EncryptionRequestPacket::serverId,
            BYTE_ARRAY, EncryptionRequestPacket::publicKey,
            BOOLEAN, EncryptionRequestPacket::shouldAuthenticate,
            EncryptionRequestPacket::new);

    public EncryptionRequestPacket {
        publicKey = publicKey.clone();
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof EncryptionRequestPacket(long otherSalt, String id, byte[] key, boolean authenticate))) return false;
        return salt() == otherSalt && shouldAuthenticate() == authenticate && serverId().equals(id) && Arrays.equals(publicKey(), key);
    }

    @Override
    public int hashCode() {
        int result = Long.hashCode(salt());
        result = 31 * result + serverId().hashCode();
        result = 31 * result + Arrays.hashCode(publicKey());
        result = 31 * result + Boolean.hashCode(shouldAuthenticate());
        return result;
    }
}
