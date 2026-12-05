package net.minestom.server.inventory.click.integration;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.InventoryType;
import net.minestom.server.inventory.click.Click;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientCloseWindowPacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static net.minestom.server.inventory.click.ClickUtils.clickPacket;
import static net.minestom.server.network.packet.client.play.ClientClickWindowPacket.ClickType.QUICK_CRAFT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
public class DragIntegrationTest {

    @Test
    public void dragAcrossPlayerWindowCloseDoesNotDuplicate(Env env) {
        var instance = env.createFlatInstance();
        var player = env.createPlayer(instance, new Pos(0, 42, 0));
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> event.setCancelled(true));
        var largeChest = new Inventory(InventoryType.CHEST_6_ROW, "Large");
        var smallChest = new Inventory(InventoryType.CHEST_3_ROW, "Small");
        player.getInventory().setCursorItem(ItemStack.of(Material.DIAMOND, 64));

        player.openInventory(largeChest);
        drag(player, largeChest.getWindowId(), 0, -999);
        drag(player, largeChest.getWindowId(), 1, 0);
        drag(player, largeChest.getWindowId(), 1, 80);
        player.addPacketToQueue(new ClientCloseWindowPacket(0));
        player.interpretPacketQueue();
        player.openInventory(smallChest);
        drag(player, smallChest.getWindowId(), 2, -999);

        assertFalse(largeChest.getViewers().contains(player));
        assertEquals(64, countDiamonds(player, largeChest, smallChest));
    }

    @Test
    public void dragDoesNotCarryIntoOpenedInventory(Env env) {
        var instance = env.createFlatInstance();
        var player = env.createPlayer(instance, new Pos(0, 42, 0));
        var chest = new Inventory(InventoryType.CHEST_3_ROW, "Chest");
        player.getInventory().setCursorItem(ItemStack.of(Material.DIAMOND, 64));

        drag(player, 0, 0, -999);
        drag(player, 0, 1, 36);
        player.openInventory(chest);
        drag(player, chest.getWindowId(), 2, -999);

        assertEquals(ItemStack.AIR, chest.getItemStack(0));
        assertEquals(ItemStack.of(Material.DIAMOND, 64), player.getInventory().getCursorItem());
    }

    @Test
    public void dragEndForAnotherWindowIsIgnored(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        var chest = new Inventory(InventoryType.CHEST_6_ROW, "Chest");
        player.getInventory().setCursorItem(ItemStack.of(Material.DIAMOND, 64));

        player.openInventory(chest);
        drag(player, chest.getWindowId(), 0, -999);
        drag(player, chest.getWindowId(), 1, 80);
        var windowItems = connection.trackIncoming(WindowItemsPacket.class);
        drag(player, 0, 2, -999);

        windowItems.assertSingle(packet -> assertEquals(0, packet.windowId()));
        assertTrue(Arrays.stream(player.getInventory().getItemStacks()).allMatch(ItemStack::isAir));
        assertEquals(ItemStack.of(Material.DIAMOND, 64), player.getInventory().getCursorItem());
    }

    @Test
    public void dragWithInvalidSlotChangesNothing(Env env) {
        var instance = env.createFlatInstance();
        var player = env.createPlayer(instance, new Pos(0, 42, 0));
        var chest = new Inventory(InventoryType.CHEST_3_ROW, "Chest");
        player.getInventory().setCursorItem(ItemStack.of(Material.DIAMOND, 64));
        player.openInventory(chest);

        assertFalse(chest.handleClick(player, new Click.LeftDrag(List.of(0, 999))));
        assertFalse(player.getInventory().handleClick(player, new Click.LeftDrag(List.of(50))));
        assertEquals(ItemStack.AIR, chest.getItemStack(0));
        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(4));
        assertEquals(ItemStack.of(Material.DIAMOND, 64), player.getInventory().getCursorItem());
    }

    private static void drag(Player player, int windowId, int button, int slot) {
        player.addPacketToQueue(clickPacket(QUICK_CRAFT, windowId, button, slot));
        player.interpretPacketQueue();
    }

    private static int countDiamonds(Player player, AbstractInventory... containers) {
        final List<ItemStack> items = new ArrayList<>(List.of(player.getInventory().getItemStacks()));
        items.add(player.getInventory().getCursorItem());
        for (AbstractInventory container : containers) items.addAll(List.of(container.getItemStacks()));
        return items.stream()
                .filter(item -> item.material() == Material.DIAMOND)
                .mapToInt(ItemStack::amount)
                .sum();
    }
}
