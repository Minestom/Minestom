package net.minestom.server;

import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.Nullable;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.XECPublicKey;
import java.security.spec.NamedParameterSpec;
import java.util.Set;

import static net.minestom.server.network.NetworkBuffer.BYTE;
import static net.minestom.server.network.NetworkBuffer.RAW_BYTES;
import static net.minestom.server.network.NetworkBuffer.VAR_INT;

public sealed interface Auth {
    record Offline() implements Auth {
    }

    /**
     * Authenticates players with Mojang and encrypts their connection.
     *
     * @param keyPair the X25519 key pair of the server, used in the key exchange with every client
     */
    record Online(KeyPair keyPair) implements Auth {
        public Online {
            Check.argCondition(!(keyPair.getPublic() instanceof XECPublicKey key)
                            || !(key.getParams() instanceof NamedParameterSpec spec)
                            || !spec.getName().equals(NamedParameterSpec.X25519.getName()),
                    "The key pair must use the X25519 curve");
        }

        public Online() {
            final KeyPair keyPair;
            try {
                keyPair = KeyPairGenerator.getInstance("X25519").generateKeyPair();
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
            this(keyPair);
        }
    }

    record Velocity(Key key) implements Auth {
        public static final String PLAYER_INFO_CHANNEL = "velocity:player_info";
        private static final String MAC_ALGORITHM = "HmacSHA256";
        private static final int SUPPORTED_FORWARDING_VERSION = 1;

        public Velocity(String secret) {
            this(secretKey(secret));
        }

        public boolean checkIntegrity(NetworkBuffer buffer) {
            final byte[] signature = new byte[32];
            for (int i = 0; i < signature.length; i++) {
                signature[i] = buffer.read(BYTE);
            }
            final long index = buffer.readIndex();
            final byte[] data = buffer.read(RAW_BYTES);
            buffer.readIndex(index);
            try {
                Mac mac = Mac.getInstance(MAC_ALGORITHM);
                mac.init(key);
                final byte[] mySignature = mac.doFinal(data);
                if (!MessageDigest.isEqual(signature, mySignature)) {
                    return false;
                }
            } catch (NoSuchAlgorithmException | InvalidKeyException e) {
                throw new RuntimeException(e);
            }
            final int version = buffer.read(VAR_INT);
            return version == SUPPORTED_FORWARDING_VERSION;
        }

        public static Key secretKey(String secret) {
            return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), MAC_ALGORITHM);
        }
    }

    record Bungee(@Nullable Set<String> bungeeGuardTokens) implements Auth {
        public Bungee {
            if (bungeeGuardTokens != null && bungeeGuardTokens.isEmpty()) {
                throw new IllegalArgumentException("BungeeGuard tokens cannot be empty");
            }
        }

        public Bungee() {
            this(null);
        }

        public boolean validToken(String token) {
            return bungeeGuardTokens == null || bungeeGuardTokens.contains(token);
        }

        public boolean guard() {
            return bungeeGuardTokens != null;
        }
    }
}
