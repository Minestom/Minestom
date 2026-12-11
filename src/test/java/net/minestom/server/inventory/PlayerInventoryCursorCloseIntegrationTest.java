package net.minestom.server.inventory;

import net.kyori.adventure.text.Component;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.event.inventory.InventoryCloseEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientCloseWindowPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
public class PlayerInventoryCursorCloseIntegrationTest {

    private static int count(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getItemStacks()) {
            if (stack.material() == material) total += stack.amount();
        }
        return total;
    }

    private static void fill(Player player, Material material) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItemStack(i, ItemStack.of(material, 64));
        }
    }

    @Test
    public void clientCloseReturnsCursorToInventory(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        player.getInventory().setItemStack(0, ItemStack.of(Material.DIAMOND, 16));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));

        player.addPacketToQueue(new ClientCloseWindowPacket(0));
        player.interpretPacketQueue();

        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
        assertEquals(32, count(player, Material.STONE));
        assertEquals(16, count(player, Material.DIAMOND));
    }

    @Test
    public void serverCloseReturnsCursorToInventory(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));

        player.closeInventory();

        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
        assertEquals(32, count(player, Material.STONE));
    }

    @Test
    public void cursorMergesWithMatchingStack(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        player.getInventory().setItemStack(0, ItemStack.of(Material.STONE, 40));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 20));

        player.closeInventory();

        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
        assertEquals(60, count(player, Material.STONE));
        assertEquals(ItemStack.of(Material.STONE, 60), player.getInventory().getItemStack(0));
    }

    @Test
    public void fullInventoryDropsCursor(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        fill(player, Material.DIAMOND);
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));
        List<ItemStack> dropped = new ArrayList<>();
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> dropped.add(event.getItemStack()));

        player.closeInventory();

        assertEquals(List.of(ItemStack.of(Material.STONE, 32)), dropped);
        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
        assertEquals(0, count(player, Material.STONE));
    }

    @Test
    public void partialCapacityDropsOnlyRemainder(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        fill(player, Material.DIAMOND);
        player.getInventory().setItemStack(0, ItemStack.of(Material.STONE, 60));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 10));
        List<ItemStack> dropped = new ArrayList<>();
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> dropped.add(event.getItemStack()));

        player.closeInventory();

        assertEquals(List.of(ItemStack.of(Material.STONE, 6)), dropped);
        assertEquals(64, count(player, Material.STONE));
        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
    }

    @Test
    public void cancelledDropKeepsRemainderOnCursor(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        fill(player, Material.DIAMOND);
        player.getInventory().setItemStack(0, ItemStack.of(Material.STONE, 60));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 10));
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> event.setCancelled(true));

        player.closeInventory();

        assertEquals(ItemStack.of(Material.STONE, 6), player.getInventory().getCursorItem());
        assertEquals(64, count(player, Material.STONE));
    }

    @Test
    public void closeEventSeesCursorItem(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));
        List<ItemStack> seen = new ArrayList<>();
        env.process().eventHandler().addListener(InventoryCloseEvent.class,
                event -> seen.add(event.getPlayer().getInventory().getCursorItem()));

        player.closeInventory();

        assertEquals(List.of(ItemStack.of(Material.STONE, 32)), seen);
    }

    @Test
    public void emptyCursorAndRepeatedCloseDoNothing(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        List<ItemStack> dropped = new ArrayList<>();
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> dropped.add(event.getItemStack()));

        player.closeInventory();
        assertTrue(dropped.isEmpty());

        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));
        player.closeInventory();
        player.closeInventory();

        assertEquals(32, count(player, Material.STONE));
        assertTrue(dropped.isEmpty());
    }

    @Test
    public void otherWindowCloseStillDropsCursor(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var chest = new Inventory(InventoryType.CHEST_2_ROW, Component.text("Test"));
        player.openInventory(chest);
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE, 32));
        List<ItemStack> dropped = new ArrayList<>();
        env.process().eventHandler().addListener(ItemDropEvent.class, event -> dropped.add(event.getItemStack()));

        player.closeInventory();

        assertEquals(List.of(ItemStack.of(Material.STONE, 32)), dropped);
        assertEquals(ItemStack.AIR, player.getInventory().getCursorItem());
    }
}
