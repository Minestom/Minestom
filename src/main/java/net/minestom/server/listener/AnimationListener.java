package net.minestom.server.listener;

import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerHandAnimationEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;

public class AnimationListener {

    public static void punchListener(ClientPunchPacket packet, Player player) {
        final ItemStack heldItem = player.getItemInMainHand();
        swingForViewers(player, PlayerHand.MAIN, heldItem.get(DataComponents.ATTACK_ANIMATION, SwingAnimation.DEFAULT));
    }

    static void interactionSwing(Player player, PlayerHand hand, ItemStack usedItem) {
        swingForViewers(player, hand, usedItem.get(DataComponents.INTERACT_ANIMATION, SwingAnimation.DEFAULT));
    }

    private static void swingForViewers(Player player, PlayerHand hand, SwingAnimation animation) {
        PlayerHandAnimationEvent handAnimationEvent = new PlayerHandAnimationEvent(player, hand);
        EventDispatcher.callCancellable(handAnimationEvent, () ->
                player.sendPacketToViewers(new SwingAnimationPacket(player.getEntityId(), hand, animation)));
    }

}
