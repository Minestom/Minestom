package net.minestom.server.listener.preplay;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class SessionKeyExchangeTest {
    private static final HexFormat HEX = HexFormat.of();
    private static final int PROTOCOL_VERSION = 1073742176;
    private static final long SALT = -8070450532247928832L;
    private static final String CLIENT_NAME = "TheMode911";
    private static final byte[] CLIENT_KEY = HEX.parseHex("302a300506032b656e032100a6f7f770d5b54cfc9c27dbccead995b5b5bf8eaf4aabe2b33be237cac7e98a03");

    @Test
    void matchesVanillaClient() throws GeneralSecurityException {
        final SessionKeyExchange.Keys keys = SessionKeyExchange.derive(serverKeyPair(), "", CLIENT_NAME, CLIENT_KEY,
                PROTOCOL_VERSION, SALT, true);
        assertArrayEquals(HEX.parseHex("425f8aefcbdfbb9e6f9fb63a29b542b326ead069f97999f7cb63853b3012ece0"), keys.signature());
        assertEquals("TUK8AJS9MU1J9NS71JQJRO5LFVB2VTH6K54CC40H", keys.authenticationDigest());
        assertArrayEquals(HEX.parseHex("251a32ccf26d6e659db22cc09c62e5a933acaa1433f64fd4"),
                keys.encrypt().update("server to client payload".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void serverNameChangesKeys() throws GeneralSecurityException {
        final SessionKeyExchange.Keys keys = SessionKeyExchange.derive(serverKeyPair(), "server", CLIENT_NAME, CLIENT_KEY,
                PROTOCOL_VERSION, SALT, true);
        assertEquals("VBDG3A325GSOEGHOAJJLVEECMJOSG902UQCTLATA", keys.authenticationDigest());
    }

    private static KeyPair serverKeyPair() throws GeneralSecurityException {
        final KeyFactory factory = KeyFactory.getInstance("XDH");
        return new KeyPair(
                factory.generatePublic(new X509EncodedKeySpec(HEX.parseHex("302a300506032b656e032100bce7c2919d62bfdad530a09ea0e1cbd22ebe23b1b70a6068d83a6d6439310915"))),
                factory.generatePrivate(new PKCS8EncodedKeySpec(HEX.parseHex("302e020100300506032b656e0422042096cb4cedc6d78a4666351950dd1d06af55611874210658966039dee8335b88fd"))));
    }
}
