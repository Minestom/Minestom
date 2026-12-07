package net.minestom.server.network.player;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minestom.server.MinecraftServer;
import net.minestom.server.crypto.PlayerPublicKey;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.OutgoingTransferEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.monitoring.EventsJFR;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.CookieRequestPacket;
import net.minestom.server.network.packet.server.common.CookieStorePacket;
import net.minestom.server.network.packet.server.common.DisconnectPacket;
import net.minestom.server.network.packet.server.common.TransferPacket;
import net.minestom.server.network.packet.server.configuration.SelectKnownPacksPacket;
import net.minestom.server.network.packet.server.login.LoginDisconnectPacket;
import net.minestom.server.network.plugin.LoginPluginMessageProcessor;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.net.SocketAddress;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A PlayerConnection is an object needed for all created {@link Player}.
 * It can be extended to create a new kind of player (NPC for instance).
 */
public abstract class PlayerConnection {
    private Player player;

    // Server & client states can differ during configuration.
    // "server" state means the state the server thinks its in.
    // "client" state means the state the client thinks its in.
    // For example, after sending start configuration but before receiving the ack,
    // the server will be in CONFIGURATION while the client is still in PLAY.
    private volatile ConnectionState serverState, clientState;

    private @Nullable PlayerPublicKey playerPublicKey;
    volatile boolean online;
    private volatile boolean wasTransferred;
    private boolean statusRequestReceived;

    @SuppressWarnings("this-escape") // deliberate self registration during construction
    private @Nullable LoginPluginMessageProcessor loginPluginMessageProcessor = new LoginPluginMessageProcessor(this);

    private @Nullable CompletableFuture<List<SelectKnownPacksPacket.Entry>> knownPacksFuture = null; // Present only when waiting for a response from the client.

    private final Map<Key, CompletableFuture<byte @Nullable []>> pendingCookieRequests = new ConcurrentHashMap<>();

    public PlayerConnection() {
        this.online = true;
        this.serverState = ConnectionState.HANDSHAKE;
        this.clientState = ConnectionState.HANDSHAKE;
    }

    /**
     * Returns a printable identifier for this connection, will be the player username
     * or the connection remote address.
     *
     * @return this connection identifier
     */
    public String getIdentifier() {
        final Player player = getPlayer();
        return player != null ?
                player.getUsername() :
                getRemoteAddress().toString();
    }

    /**
     * Serializes the packet and send it to the client.
     *
     * @param packet the packet to send
     */
    public abstract void sendPacket(SendablePacket packet);

    public void sendPackets(Collection<? extends SendablePacket> packets) {
        packets.forEach(this::sendPacket);
    }

    public void sendPackets(SendablePacket... packets) {
        sendPackets(List.of(packets));
    }

    /**
     * Gets the remote address of the client.
     *
     * @return the remote address
     */
    public abstract SocketAddress getRemoteAddress();

    /**
     * Gets protocol version of client.
     *
     * @return the protocol version
     */
    public int getProtocolVersion() {
        return MinecraftServer.PROTOCOL_VERSION;
    }

    /**
     * Gets the server address that the client used to connect.
     * <p>
     * WARNING: it is given by the client, it is possible for it to be wrong.
     *
     * @return the server address used
     */
    public @Nullable String getServerAddress() {
        return MinecraftServer.getServer().getAddress();
    }


    /**
     * Gets the server port that the client used to connect.
     * <p>
     * WARNING: it is given by the client, it is possible for it to be wrong.
     *
     * @return the server port used
     */
    public int getServerPort() {
        return MinecraftServer.getServer().getPort();
    }

    /**
     * Gets the properties the client appended to the server address. A server that transfers the client
     * chooses them with {@link TransferPacket}. When the client followed an SRV record, the {@code _o}
     * property holds the address it was originally given.
     * <p>
     * WARNING: they are given by the client, they can hold anything.
     *
     * @return the properties, empty when the client sent none
     */
    public @Unmodifiable Map<String, String> getConnectionProperties() {
        return Map.of();
    }


    /**
     * Kicks the player with a reason.
     *
     * @param component the reason
     */
    public void kick(Component component) {
        // Packet type depends on the current player connection state
        final ServerPacket disconnectPacket;
        if (serverState == ConnectionState.LOGIN) {
            disconnectPacket = new LoginDisconnectPacket(component);
        } else {
            disconnectPacket = new DisconnectPacket(component);
        }
        sendPacket(disconnectPacket);
        disconnect();
    }

    /**
     * Forcing the player to disconnect.
     */
    public void disconnect() {
        this.online = false;
        final Player player = MinecraftServer.getConnectionManager().getPlayer(this);
        if (player != null) {
            MinecraftServer.getConnectionManager().removePlayer(this);
            if (serverState == ConnectionState.PLAY && !player.isRemoved())
                player.scheduleNextTick(Entity::remove);
            else {
                EventDispatcher.call(new PlayerDisconnectEvent(player));
                EventsJFR.newPlayerLeave(player.getUuid()).commit();
            }
        }
    }

    /**
     * Gets the player linked to this connection.
     *
     * @return the player, can be null if not initialized yet
     */
    public @Nullable Player getPlayer() {
        return player;
    }

    /**
     * Changes the player linked to this connection.
     * <p>
     * WARNING: unsafe.
     *
     * @param player the player
     */
    public void setPlayer(Player player) {
        this.player = player;
    }

    /**
     * Gets if the client is still connected to the server.
     *
     * @return true if the player is online, false otherwise
     */
    public boolean isOnline() {
        return online;
    }

    /**
     * Marks the single status request permitted during a server-list ping exchange.
     *
     * @return {@code true} for the first request, {@code false} for duplicates
     */
    @ApiStatus.Internal
    public boolean markStatusRequestReceived() {
        if (statusRequestReceived) return false;
        statusRequestReceived = true;
        return true;
    }

    /**
     * @deprecated Use {@link #getClientState()} or {@link #getServerState()} instead.
     */
    @Deprecated(forRemoval = true)
    public ConnectionState getConnectionState() {
        return getClientState();
    }

    public ConnectionState getServerState() {
        return serverState;
    }

    public ConnectionState getClientState() {
        return clientState;
    }

    public void setClientState(ConnectionState clientState) {
        if (this.clientState == ConnectionState.HANDSHAKE)
            this.serverState = clientState;
        this.clientState = clientState;
    }

    public void setServerState(ConnectionState serverState) {
        this.serverState = serverState;
        if (serverState != ConnectionState.LOGIN) {
            // Clear the plugin request map (it is not used beyond login)
            this.loginPluginMessageProcessor = null;
        }
    }

    public @Nullable PlayerPublicKey playerPublicKey() {
        return playerPublicKey;
    }

    public void setPlayerPublicKey(PlayerPublicKey playerPublicKey) {
        this.playerPublicKey = playerPublicKey;
    }

    public void storeCookie(String key, byte[] data) {
        sendPacket(new CookieStorePacket(key, data));
    }

    public CompletableFuture<byte @Nullable []> fetchCookie(String key) {
        if (serverState == ConnectionState.CONFIGURATION && getPlayer() == null) {
            // This is a bit of an unfortunate limitation. The player provider blocks the player read virtual
            // thread waiting for the player provider so a cookie response would never be received and the
            // process would deadlock.
            // We cannot create the player provider without blocking the read thread because the client
            // has already sent the initial settings packet, and we need the Player to process the response.
            // We could store the settings on the connection, but it does not seem worth to get around this case.
            throw new IllegalStateException("Cannot fetch cookie in PlayerProvider, use AsyncPlayerPreLoginEvent or AsyncPlayerConfigurationEvent");
        }
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        pendingCookieRequests.put(Key.key(key), future);
        sendPacket(new CookieRequestPacket(key));
        return future;
    }

    @ApiStatus.Internal
    public void receiveCookieResponse(String key, byte @Nullable [] data) {
        CompletableFuture<byte[]> future = pendingCookieRequests.remove(Key.key(key));
        if (future != null) {
            future.complete(data);
        }
    }

    /**
     * Gets the login plugin message processor, only available during the login state.
     */
    @ApiStatus.Internal
    public LoginPluginMessageProcessor loginPluginMessageProcessor() {
        return Objects.requireNonNull(this.loginPluginMessageProcessor,
                "Login plugin message processor is only available during the login state.");
    }

    @ApiStatus.Internal
    public CompletableFuture<List<SelectKnownPacksPacket.Entry>> requestKnownPacks(List<SelectKnownPacksPacket.Entry> serverPacks) {
        Check.stateCondition(knownPacksFuture != null, "Known packs already pending");
        sendPacket(new SelectKnownPacksPacket(serverPacks));
        final CompletableFuture<List<SelectKnownPacksPacket.Entry>> future = new CompletableFuture<>();
        this.knownPacksFuture = future;
        return future;
    }

    @ApiStatus.Internal
    public void receiveKnownPacksResponse(List<SelectKnownPacksPacket.Entry> clientPacks) {
        final var future = knownPacksFuture;
        if (future != null) {
            future.complete(clientPacks);
            knownPacksFuture = null;
        }
    }

    /**
     * Attempts to transfer the player to another server, using the {@link TransferPacket}.
     *
     * @param host the host, usually an IP or domain name.
     * @param port the port, usually 25565.
     */
    public void transfer(String host, int port) {
        transfer(host, port, Map.of());
    }

    /**
     * Attempts to transfer the player to another server, using the {@link TransferPacket}.
     *
     * @param host       the host, usually an IP or domain name.
     * @param port       the port, usually 25565.
     * @param properties the properties the client appends to the address in its handshake with the target server
     */
    public void transfer(String host, int port, Map<String, String> properties) {
        OutgoingTransferEvent event = new OutgoingTransferEvent(this.player, host, port, properties);
        EventDispatcher.callCancellable(event, () -> this.sendPacket(
                new TransferPacket(event.getHost(), event.getPort(), event.getProperties())));
    }

    /**
     * Returns whether the player has indicated that they were redirected from another server.
     *
     * @return true if the client marked itself as transferred, false otherwise
     */
    public boolean wasTransferred() {
        return this.wasTransferred;
    }

    @ApiStatus.Internal
    public void markTransferred(boolean wasTransferred) {
        if (!wasTransferred && this.wasTransferred) {
            throw new IllegalStateException("Cannot mark transferred connection as non-transferred");
        }

        this.wasTransferred = wasTransferred;
    }

    @Override
    public String toString() {
        return "PlayerConnection{" +
                "serverState=" + serverState +
                ", clientState=" + clientState +
                ", identifier=" + getIdentifier() +
                '}';
    }
}
