package net.minestom.server.listener.preplay;

import org.jetbrains.annotations.ApiStatus;

import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PublicKey;
import java.security.interfaces.XECPublicKey;
import java.security.spec.NamedParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Random;

/**
 * The server side of the login key exchange. The server is peer A and the client is peer B.
 */
@ApiStatus.Internal
public final class SessionKeyExchange {
    private static final byte[] HKDF_SALT = ByteBuffer.allocate(3 * Long.BYTES)
            .putLong(3195254534265565831L)
            .putLong(8302438179253405948L)
            .putLong(6794457759077931664L)
            .array();
    private static final byte SEPARATOR = '+';
    private static final String BASE32_HEX = "0123456789ABCDEFGHIJKLMNOPQRSTUV";
    private static final int AUTHENTICATION_DIGEST_LENGTH = 25;
    private static final String STREAM_CIPHER = "AES/CFB8/NoPadding";

    /**
     * The keys of one connection.
     *
     * @param signature            the HMAC the client must send back
     * @param authenticationDigest the server id to authenticate the client with Mojang
     * @param encrypt              the cipher for data sent to the client
     * @param decrypt              the cipher for data received from the client
     */
    public record Keys(byte[] signature, String authenticationDigest, Cipher encrypt, Cipher decrypt) {
    }

    private SessionKeyExchange() {
    }

    public static Keys derive(KeyPair serverKeyPair, String serverName, String clientName,
                       byte[] encodedClientKey, int protocolVersion, long salt,
                       boolean authenticate) throws GeneralSecurityException {
        final PublicKey clientKey = KeyFactory.getInstance("XDH").generatePublic(new X509EncodedKeySpec(encodedClientKey));
        if (!(clientKey instanceof XECPublicKey xecKey) || !(xecKey.getParams() instanceof NamedParameterSpec spec)
                || !spec.getName().equals(NamedParameterSpec.X25519.getName())) {
            throw new GeneralSecurityException("The client key must use the X25519 curve");
        }
        final byte[] serverKey = serverKeyPair.getPublic().getEncoded();
        final String peers = "a=" + serverName + ";b=" + clientName;
        final String connectionParams = peers + ";protocol=" + protocolVersion;

        final KeyAgreement agreement = KeyAgreement.getInstance("XDH");
        agreement.init(serverKeyPair.getPrivate());
        agreement.doPhase(clientKey, true);
        final HKDFParameterSpec.Builder extract = HKDFParameterSpec.ofExtract()
                .addIKM(agreement.generateSecret())
                .addSalt(ByteBuffer.allocate(Long.BYTES).putLong(salt).array())
                .addSalt(HKDF_SALT);
        final KDF kdf = KDF.getInstance("HKDF-SHA256");
        final SecretKey serverToClient = kdf.deriveKey("AES", extract.thenExpand(info("a_to_b;" + connectionParams), 16));
        final SecretKey clientToServer = kdf.deriveKey("AES", extract.thenExpand(info("b_to_a;" + connectionParams), 16));
        final SecretKey authenticationKey = kdf.deriveKey("HmacSHA256", extract.thenExpand(info("authenticate;" + peers), 32));
        final SecretKey integrityKey = kdf.deriveKey("HmacSHA256", extract.thenExpand(info("verify;" + peers), 32));

        final Mac integrity = Mac.getInstance("HmacSHA256");
        integrity.init(integrityKey);
        integrity.update(ByteBuffer.allocate(Integer.BYTES).putInt(protocolVersion).array());
        integrity.update(SEPARATOR);
        integrity.update(ByteBuffer.allocate(Long.BYTES).putLong(salt).array());
        integrity.update(SEPARATOR);
        integrity.update((byte) (authenticate ? 1 : 2));
        integrity.update(SEPARATOR);
        integrity.update(serverName.getBytes(StandardCharsets.UTF_8));
        integrity.update(SEPARATOR);
        integrity.update(serverKey);
        integrity.update(SEPARATOR);
        integrity.update(clientName.getBytes(StandardCharsets.UTF_8));
        integrity.update(SEPARATOR);
        integrity.update(encodedClientKey);
        final byte[] signature = integrity.doFinal();

        final Mac authentication = Mac.getInstance("HmacSHA256");
        authentication.init(authenticationKey);
        authentication.update(serverKey);
        authentication.update(SEPARATOR);
        authentication.update(encodedClientKey);
        final byte[] authenticationDigest = authentication.doFinal();
        final StringBuilder serverId = new StringBuilder();
        for (int i = 0; i < AUTHENTICATION_DIGEST_LENGTH; i += 5) {
            long group = 0;
            for (int j = 0; j < 5; j++) group = (group << 8) | (authenticationDigest[i + j] & 0xFF);
            for (int shift = 35; shift >= 0; shift -= 5) serverId.append(BASE32_HEX.charAt((int) (group >>> shift) & 31));
        }

        final Random ivRandom = new Random(Arrays.hashCode(signature));
        final byte[] serverToClientIv = new byte[16];
        final byte[] clientToServerIv = new byte[16];
        ivRandom.nextBytes(serverToClientIv);
        ivRandom.nextBytes(clientToServerIv);
        final Cipher encrypt = Cipher.getInstance(STREAM_CIPHER);
        encrypt.init(Cipher.ENCRYPT_MODE, serverToClient, new IvParameterSpec(serverToClientIv));
        final Cipher decrypt = Cipher.getInstance(STREAM_CIPHER);
        decrypt.init(Cipher.DECRYPT_MODE, clientToServer, new IvParameterSpec(clientToServerIv));
        return new Keys(signature, serverId.toString(), encrypt, decrypt);
    }

    private static byte[] info(String label) {
        return label.getBytes(StandardCharsets.UTF_8);
    }
}
