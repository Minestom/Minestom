package net.minestom.server.network.packet;

import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.play.DeclareCommandsPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.HAS_REDIRECT;
import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.HAS_SUGGESTION_TYPE;
import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.IS_EXECUTABLE;
import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.TYPE_ARGUMENT;
import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.TYPE_LITERAL;
import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.TYPE_ROOT;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class DeclareCommandsPacketTest {

    @Test
    void testWriteGameProfileArg() {
        var root = new DeclareCommandsPacket.Node((byte) TYPE_ARGUMENT, new int[0], 0,
                "", ArgumentParserType.GAME_PROFILE, null,
                "");
        var packet = new DeclareCommandsPacket(List.of(root), 0);

        assertEquals(packet, roundTrip(packet));
    }

    @Test
    void testRoundTripEveryNodeKind() {
        var root = new DeclareCommandsPacket.Node((byte) TYPE_ROOT, new int[]{1, 2}, 0,
                "", null, null,
                "");
        var literal = new DeclareCommandsPacket.Node((byte) (TYPE_LITERAL | IS_EXECUTABLE | HAS_REDIRECT), new int[0], 0,
                "alias", null, null,
                "");
        var argument = new DeclareCommandsPacket.Node((byte) (TYPE_ARGUMENT | IS_EXECUTABLE | HAS_SUGGESTION_TYPE), new int[0], 0,
                "amount", ArgumentParserType.INTEGER, new byte[]{0x03, 0, 0, 0, 1, 0, 0, 0, 64},
                "minecraft:ask_server");
        var packet = new DeclareCommandsPacket(List.of(root, literal, argument), 0);

        assertEquals(packet, roundTrip(packet));
    }

    private static DeclareCommandsPacket roundTrip(DeclareCommandsPacket packet) {
        var array = NetworkBuffer.makeArray(DeclareCommandsPacket.SERIALIZER, packet);
        return NetworkBuffer.wrap(array, 0, array.length).read(DeclareCommandsPacket.SERIALIZER);
    }
}
