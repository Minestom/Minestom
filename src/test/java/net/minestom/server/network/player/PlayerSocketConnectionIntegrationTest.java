package net.minestom.server.network.player;

import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.configuration.FinishConfigurationPacket;
import net.minestom.server.property.ServerProperties;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnvTest
final class PlayerSocketConnectionIntegrationTest {
    private static final int PLUGIN_MESSAGE_OVERHEAD = 8;

    @Test
    @Timeout(30)
    void keepsServerStateUntilPacketIsWritten(Env env) throws Exception {
        try (ServerSocketChannel server = ServerSocketChannel.open()
                .bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
             SocketChannel client = SocketChannel.open(server.getLocalAddress());
             SocketChannel channel = server.accept();
             InputStream input = Channels.newInputStream(client)) {
            Thread.startVirtualThread(new FutureTask<>(() -> input.transferTo(OutputStream.nullOutputStream())));

            final PlayerSocketConnection connection = new PlayerSocketConnection(channel,
                    channel.getRemoteAddress(), Thread.currentThread(), Thread.currentThread());
            connection.setServerState(ConnectionState.CONFIGURATION);

            final int size = ServerProperties.POOLED_BUFFER_SIZE.get();
            connection.sendPacket(new PluginMessagePacket("a:b", new byte[size - PLUGIN_MESSAGE_OVERHEAD]));
            connection.sendPacket(new FinishConfigurationPacket());

            connection.flushSync();
            assertEquals(ConnectionState.CONFIGURATION, connection.getServerState());

            connection.flushSync();
            assertEquals(ConnectionState.PLAY, connection.getServerState());
        }
    }
}
