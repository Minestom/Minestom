package net.minestom.server.listener;

import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerSetTestBlockEvent;
import net.minestom.server.network.packet.client.play.ClientSetTestBlockPacket;

public final class TestBlockListener {

    public static void listener(ClientSetTestBlockPacket packet, Player player) {
        PlayerSetTestBlockEvent event = new PlayerSetTestBlockEvent(
                player,
                packet.blockPosition().asBlockVec(),
                packet.mode(),
                packet.message()
        );

        EventDispatcher.call(event);
    }
}