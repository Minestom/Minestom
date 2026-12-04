package net.minestom.server.network.packet;

import net.minestom.server.command.ArgumentParserType;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.packet.server.play.DeclareCommandsPacket;
import org.junit.jupiter.api.Test;

import java.util.List;

import static net.minestom.server.network.packet.server.play.DeclareCommandsPacket.getFlag;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class DeclareCommandsPacketTest {

    @Test
    void testWriteGameProfileArg() {
        var root = new DeclareCommandsPacket.Node(getFlag(DeclareCommandsPacket.NodeType.ARGUMENT, false, false, false), new int[0], 0,
                "", ArgumentParserType.GAME_PROFILE, null,
                "");
        var packet = new DeclareCommandsPacket(List.of(root), 0);

        assertEquals(packet, roundTrip(packet));
    }

    @Test
    void testRoundTripEveryNodeKind() {
        var root = new DeclareCommandsPacket.Node(getFlag(DeclareCommandsPacket.NodeType.ROOT, false, false, false), new int[]{1, 2}, 0,
                "", null, null,
                "");
        var literal = new DeclareCommandsPacket.Node(getFlag(DeclareCommandsPacket.NodeType.LITERAL, true, true, false), new int[0], 0,
                "alias", null, null,
                "");
        var argument = new DeclareCommandsPacket.Node(getFlag(DeclareCommandsPacket.NodeType.ARGUMENT, true, false, true), new int[0], 0,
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
