package net.minestom.server.listener.preplay;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.Auth;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.client.configuration.ClientFinishConfigurationPacket;
import net.minestom.server.network.packet.client.configuration.ClientSelectKnownPacksPacket;
import net.minestom.server.network.packet.client.login.ClientEncryptionResponsePacket;
import net.minestom.server.network.packet.client.login.ClientLoginAcknowledgedPacket;
import net.minestom.server.network.packet.client.login.ClientLoginPluginResponsePacket;
import net.minestom.server.network.packet.client.login.ClientLoginStartPacket;
import net.minestom.server.network.packet.client.login.ClientOptionsAppliedPacket;
import net.minestom.server.network.packet.client.play.ClientConfigurationAckPacket;
import net.minestom.server.network.packet.server.login.ApplyOptionsPacket;
import net.minestom.server.network.packet.server.login.EncryptionRequestPacket;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import net.minestom.server.network.player.PlayerSocketConnection;
import net.minestom.server.network.plugin.LoginPlugin;
import net.minestom.server.network.plugin.LoginPluginMessageProcessor;
import net.minestom.server.utils.StringUtils;
import net.minestom.server.utils.mojang.MojangUtils;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.minestom.server.network.NetworkBuffer.STRING;

public final class LoginListener {
    private static final SecureRandom SALT_RANDOM = new SecureRandom();
    private static final String SERVER_NAME = "";

    private static final Component ALREADY_CONNECTED = Component.text("You are already on this server", NamedTextColor.RED);
    private static final Component ERROR_DURING_LOGIN = Component.text("Error during login!", NamedTextColor.RED);
    private static final Component ERROR_MALFORMED_USERNAME = Component.text("Malformed username!", NamedTextColor.RED);
    private static final Component ENCRYPTION_FAILED = Component.text("Encryption failed!", NamedTextColor.RED);
    private static final Component ERROR_MOJANG_RESPONSE = Component.text("Failed to contact Mojang's Session Servers (Are they down?)", NamedTextColor.RED);
    private static final Component CONFIGURATION_FINISHED_EARLY = Component.text("Configuration finished too early!", NamedTextColor.RED);

    public static final Component INVALID_PROXY_RESPONSE = Component.text("Invalid proxy response!", NamedTextColor.RED);

    public static void loginStartListener(ClientLoginStartPacket packet, PlayerConnection connection) {
        if (!StringUtils.isValidUsername(packet.username())) {
            connection.kick(ERROR_MALFORMED_USERNAME);
            return;
        }

        final Auth auth = MinecraftServer.process().auth();
        final boolean isSocketConnection = connection instanceof PlayerSocketConnection;
        // Proxy support (only for socket clients) and cache the login username
        if (isSocketConnection) {
            PlayerSocketConnection socketConnection = (PlayerSocketConnection) connection;
            socketConnection.UNSAFE_setLoginUsername(packet.username());
            // Velocity support
            if (auth instanceof Auth.Velocity) {
                // Dont block the connection so we can still read more packets
                var _ = connection.loginPluginMessageProcessor().request(Auth.Velocity.PLAYER_INFO_CHANNEL, new byte[0])
                        .thenAccept(response -> handleVelocityProxyResponse(socketConnection, response));
                return;
            }
        }

        if (auth instanceof Auth.Online(KeyPair keyPair) && isSocketConnection) {
            // Mojang auth
            if (MinecraftServer.getConnectionManager().getOnlinePlayerByUsername(packet.username()) != null) {
                connection.kick(ALREADY_CONNECTED);
                return;
            }
            final PlayerSocketConnection socketConnection = (PlayerSocketConnection) connection;

            final long salt = SALT_RANDOM.nextLong();
            socketConnection.setKeyExchangeSalt(salt);
            socketConnection.sendPacket(new EncryptionRequestPacket(salt, SERVER_NAME, keyPair.getPublic().getEncoded(), true));
        } else {
            // Offline
            final GameProfile gameProfile;
            if (auth instanceof Auth.Bungee) {
                // LEGACY FORWARDING
                // Use game profile set during handshake
                assert connection instanceof PlayerSocketConnection;
                final GameProfile bungeeProfile = ((PlayerSocketConnection) connection).gameProfile();
                assert bungeeProfile != null;
                gameProfile = new GameProfile(bungeeProfile.uuid(), packet.username(), bungeeProfile.properties());
            } else {
                gameProfile = new GameProfile(packet.profileId(), packet.username());
            }
            enterConfig(connection, gameProfile);
        }
    }

    public static void loginEncryptionResponseListener(ClientEncryptionResponsePacket packet, PlayerConnection connection) {
        if (!(MinecraftServer.process().auth() instanceof Auth.Online(KeyPair keyPair))) {
            connection.kick(Component.text("Encryption is not supported in offline mode", NamedTextColor.RED));
            return;
        }

        // Encryption is only support for socket connection¬
        if (!(connection instanceof PlayerSocketConnection socketConnection)) return;
        final String loginUsername = socketConnection.getLoginUsername();
        if (loginUsername == null || loginUsername.isEmpty()) {
            // Shouldn't happen, but in case
            connection.kick(ERROR_MALFORMED_USERNAME);
            return;
        }

        final SessionKeyExchange.Keys keys;
        try { //TODO rotate keys here every 60s for example like vanilla
            keys = SessionKeyExchange.derive(keyPair, SERVER_NAME, loginUsername, packet.publicKey(),
                    MinecraftServer.PROTOCOL_VERSION, socketConnection.getKeyExchangeSalt(), true);
        } catch (GeneralSecurityException e) {
            MinecraftServer.LOGGER.error("Connection {} failed initializing encryption.", socketConnection.getRemoteAddress(), e);
            connection.kick(ENCRYPTION_FAILED);
            return;
        }
        if (!MessageDigest.isEqual(keys.signature(), packet.signature())) {
            MinecraftServer.LOGGER.error("Encryption failed for {}", loginUsername);
            connection.kick(ENCRYPTION_FAILED);
            return;
        }

        try {
            final JsonObject gameProfileJson = MojangUtils.authenticateSession(loginUsername, keys.authenticationDigest(), socketConnection.getRemoteAddress());

            // We have verified the session, parse response.
            final UUID profileUUID = UUID.fromString(gameProfileJson.get("id").getAsString()
                    .replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
            final String profileName = gameProfileJson.get("name").getAsString();

            MinecraftServer.LOGGER.info("UUID of player {} is {}", profileName, profileUUID);
            List<GameProfile.Property> propertyList = new ArrayList<>();
            for (JsonElement element : gameProfileJson.get("properties").getAsJsonArray()) {
                JsonObject object = element.getAsJsonObject();
                propertyList.add(new GameProfile.Property(object.get("name").getAsString(), object.get("value").getAsString(), object.get("signature").getAsString()));
            }
            socketConnection.UNSAFE_setProfile(new GameProfile(profileUUID, profileName, propertyList));
            socketConnection.setPendingEncryption(keys.encrypt(), keys.decrypt());
            socketConnection.sendPacket(new ApplyOptionsPacket(ApplyOptionsPacket.OPTION_ENCRYPTION));
        } catch (IOException e) {
            socketConnection.kick(ERROR_MOJANG_RESPONSE);
            MinecraftServer.getExceptionManager().handleException(e);
        } catch (Exception e) {
            socketConnection.kick(ERROR_DURING_LOGIN);
            MinecraftServer.getExceptionManager().handleException(e);
        }
    }

    public static void optionsAppliedListener(ClientOptionsAppliedPacket ignored, PlayerConnection connection) {
        if (!(connection instanceof PlayerSocketConnection socketConnection)) return;
        final GameProfile gameProfile = socketConnection.gameProfile();
        if (gameProfile == null || !socketConnection.enablePendingEncryption()) {
            connection.kick(ENCRYPTION_FAILED);
            return;
        }
        enterConfig(connection, gameProfile);
    }

    private static void handleVelocityProxyResponse(PlayerSocketConnection socketConnection, LoginPlugin.Response response) {
        if (!(MinecraftServer.process().auth() instanceof Auth.Velocity velocity)) {
            socketConnection.kick(Component.text("Login plugin response is not supported in this auth mode", NamedTextColor.RED));
            return;
        }

        final byte[] data = response.payload();
        SocketAddress socketAddress = null;
        GameProfile gameProfile = null;
        boolean success = false;
        if (data != null && data.length > 0) {
            NetworkBuffer buffer = NetworkBuffer.wrap(data, 0, data.length);
            success = velocity.checkIntegrity(buffer);
            if (success) {
                // Get the real connection address
                final InetAddress address;
                try {
                    address = InetAddress.getByName(buffer.read(STRING));
                } catch (UnknownHostException e) {
                    socketConnection.kick(INVALID_PROXY_RESPONSE);
                    MinecraftServer.getExceptionManager().handleException(e);
                    return;
                }
                final int port = ((InetSocketAddress) socketConnection.getRemoteAddress()).getPort();
                socketAddress = new InetSocketAddress(address, port);
                gameProfile = GameProfile.SERIALIZER.read(buffer);
            }
        }
        if (!success) {
            socketConnection.kick(INVALID_PROXY_RESPONSE);
            return;
        }
        socketConnection.setRemoteAddress(socketAddress);
        enterConfig(socketConnection, gameProfile);
    }

    public static void loginPluginResponseListener(ClientLoginPluginResponsePacket packet, PlayerConnection connection) {
        try {
            LoginPluginMessageProcessor messageProcessor = connection.loginPluginMessageProcessor();
            messageProcessor.handleResponse(packet.messageId(), packet.data());
        } catch (Throwable t) {
            connection.kick(ERROR_DURING_LOGIN);
            MinecraftServer.LOGGER.error("Error handling Login Plugin Response", t);
            MinecraftServer.getExceptionManager().handleException(t);
        }
    }

    public static void loginAckListener(ClientLoginAcknowledgedPacket ignored, PlayerConnection connection) {
        if (!(connection instanceof PlayerSocketConnection socketConnection))
            throw new UnsupportedOperationException("Only socket");
        final GameProfile gameProfile = socketConnection.gameProfile();
        assert gameProfile != null;
        try {
            final Player player = MinecraftServer.getConnectionManager().createPlayer(connection, gameProfile);
            executeConfig(player, true);
        } catch (Throwable t) {
            MinecraftServer.getExceptionManager().handleException(t);
            connection.kick(ERROR_DURING_LOGIN);
        }
    }

    public static void configAckListener(ClientConfigurationAckPacket packet, Player player) {
        executeConfig(player, false);
    }

    public static void selectKnownPacks(ClientSelectKnownPacksPacket packet, Player player) {
        player.getPlayerConnection().receiveKnownPacksResponse(packet.entries());
    }

    public static void finishConfigListener(ClientFinishConfigurationPacket packet, Player player) {
        final PlayerConnection connection = player.getPlayerConnection();
        if (connection.getServerState() != ConnectionState.PLAY) {
            // The server has not sent its own finish packet yet, so the player has no spawning instance.
            connection.kick(CONFIGURATION_FINISHED_EARLY);
            return;
        }
        MinecraftServer.getConnectionManager().transitionConfigToPlay(player);
    }

    private static void enterConfig(PlayerConnection connection, GameProfile gameProfile) {
        Thread.startVirtualThread(() -> {
            try {
                MinecraftServer.getConnectionManager().transitionLoginToConfig(connection, gameProfile);
            } catch (Throwable t) {
                MinecraftServer.getExceptionManager().handleException(t);
            }
        });
    }

    private static void executeConfig(Player player, boolean isFirstConfig) {
        // We have to create another thread (even though we should already be in a virtual thread)
        // because configuration handling involves waiting for the client to send a known packs packet.
        // Which mean that we have to free up the current thread to continue reading the socket.
        Thread.startVirtualThread(() -> {
            try {
                MinecraftServer.getConnectionManager().doConfiguration(player, isFirstConfig);
            } catch (Throwable t) {
                MinecraftServer.getExceptionManager().handleException(t);
                player.kick(ERROR_DURING_LOGIN);
            }
        });
    }
}
