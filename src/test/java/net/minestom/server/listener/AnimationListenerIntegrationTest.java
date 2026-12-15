package net.minestom.server.listener;

import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.network.packet.client.play.ClientPlayerBlockPlacementPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import net.minestom.testing.TestConnection;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnvTest
public class AnimationListenerIntegrationTest {

    @Test
    public void punchSwingsWithHeldItemAnimation(Env env) {
        Instance instance = env.createFlatInstance();
        Player player = env.createPlayer(instance, new Pos(0, 42, 0));
        TestConnection viewer = env.createConnection();
        viewer.connect(instance, new Pos(1, 42, 0));

        SwingAnimation stab = new SwingAnimation(SwingAnimation.Type.STAB, 3);
        player.setItemInMainHand(ItemStack.of(Material.TRIDENT).with(DataComponents.ATTACK_ANIMATION, stab));

        var tracker = viewer.trackIncoming(SwingAnimationPacket.class);
        player.addPacketToQueue(new ClientPunchPacket());
        player.interpretPacketQueue();
        tracker.assertSingle(packet -> {
            assertEquals(player.getEntityId(), packet.entityId());
            assertEquals(PlayerHand.MAIN, packet.hand());
            assertEquals(stab, packet.animation());
        });
    }

    @Test
    public void punchSwingsWithDefaultAnimation(Env env) {
        Instance instance = env.createFlatInstance();
        Player player = env.createPlayer(instance, new Pos(0, 42, 0));
        TestConnection viewer = env.createConnection();
        viewer.connect(instance, new Pos(1, 42, 0));

        player.setItemInMainHand(ItemStack.of(Material.STICK));

        var tracker = viewer.trackIncoming(SwingAnimationPacket.class);
        player.addPacketToQueue(new ClientPunchPacket());
        player.interpretPacketQueue();
        tracker.assertSingle(packet -> assertEquals(SwingAnimation.DEFAULT, packet.animation()));
    }

    @Test
    public void placementSwingsUsedHandForViewersOnly(Env env) {
        Instance instance = env.createFlatInstance();
        TestConnection connection = env.createConnection();
        Player player = connection.connect(instance, new Pos(0, 40, 0));
        TestConnection viewer = env.createConnection();
        viewer.connect(instance, new Pos(1, 42, 0));

        SwingAnimation stab = new SwingAnimation(SwingAnimation.Type.STAB, 3);
        player.setItemInOffHand(ItemStack.of(Material.STONE).with(DataComponents.INTERACT_ANIMATION, stab));

        var viewerTracker = viewer.trackIncoming(SwingAnimationPacket.class);
        var selfTracker = connection.trackIncoming(SwingAnimationPacket.class);
        place(player, PlayerHand.OFF);

        assertEquals(Block.STONE, instance.getBlock(2, 40, 0));
        viewerTracker.assertSingle(packet -> {
            assertEquals(player.getEntityId(), packet.entityId());
            assertEquals(PlayerHand.OFF, packet.hand());
            assertEquals(stab, packet.animation());
        });
        selfTracker.assertEmpty();
    }

    @Test
    public void blockingInteractionSwings(Env env) {
        Instance instance = env.createFlatInstance();
        Player player = env.createPlayer(instance, new Pos(0, 40, 0));
        TestConnection viewer = env.createConnection();
        viewer.connect(instance, new Pos(1, 42, 0));

        player.setItemInMainHand(ItemStack.of(Material.STONE));
        env.listen(PlayerBlockInteractEvent.class).followup(event -> event.setBlockingItemUse(true));

        var tracker = viewer.trackIncoming(SwingAnimationPacket.class);
        place(player, PlayerHand.MAIN);

        assertEquals(Block.AIR, instance.getBlock(2, 40, 0));
        tracker.assertSingle(packet -> assertEquals(PlayerHand.MAIN, packet.hand()));
    }

    @Test
    public void armorEquipSwings(Env env) {
        Instance instance = env.createFlatInstance();
        Player player = env.createPlayer(instance, new Pos(0, 42, 0));
        TestConnection viewer = env.createConnection();
        viewer.connect(instance, new Pos(1, 42, 0));

        ItemStack boots = ItemStack.of(Material.DIAMOND_BOOTS);
        player.setItemInMainHand(boots);

        var tracker = viewer.trackIncoming(SwingAnimationPacket.class);
        player.addPacketToQueue(new ClientUseItemPacket(PlayerHand.MAIN, 1, 0f, 0f));
        player.interpretPacketQueue();

        assertEquals(boots, player.getEquipment(EquipmentSlot.BOOTS));
        tracker.assertSingle(packet -> {
            assertEquals(PlayerHand.MAIN, packet.hand());
            assertEquals(SwingAnimation.DEFAULT, packet.animation());
        });
    }

    private static void place(Player player, PlayerHand hand) {
        player.addPacketToQueue(new ClientPlayerBlockPlacementPacket(hand, new Pos(2, 39, 0), BlockFace.TOP,
                0.5f, 1f, 0.5f, false, false, 1));
        player.interpretPacketQueue();
    }
}
