package net.minestom.server.network.packet.client.login;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;
import net.minestom.server.network.packet.client.ClientPacket;

import java.util.Arrays;

import static net.minestom.server.network.NetworkBuffer.BYTE_ARRAY;
import static net.minestom.server.network.NetworkBuffer.FixedRawBytes;

/**
 * Completes the session key exchange started by the server.
 *
 * @param publicKey the X.509 encoding of the client X25519 public key
 * @param signature the 32 byte HMAC of the key exchange parameters, proving the client derived the same keys
 */
public record ClientEncryptionResponsePacket(byte[] publicKey,
                                             byte[] signature) implements ClientPacket.Login {
    public static final int SIGNATURE_LENGTH = 32;

    public static final NetworkBuffer.Type<ClientEncryptionResponsePacket> SERIALIZER = NetworkBufferTemplate.template(
            BYTE_ARRAY, ClientEncryptionResponsePacket::publicKey,
            FixedRawBytes(SIGNATURE_LENGTH), ClientEncryptionResponsePacket::signature,
            ClientEncryptionResponsePacket::new);

    public ClientEncryptionResponsePacket {
        publicKey = publicKey.clone();
        signature = signature.clone();
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof ClientEncryptionResponsePacket(byte[] key, byte[] otherSignature))) return false;
        return Arrays.equals(publicKey(), key) && Arrays.equals(signature(), otherSignature);
    }

    @Override
    public int hashCode() {
        int result = Arrays.hashCode(publicKey());
        result = 31 * result + Arrays.hashCode(signature());
        return result;
    }
}
