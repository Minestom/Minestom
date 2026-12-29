package net.minestom.server.inventory;

import net.kyori.adventure.text.Component;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.inventory.InventoryBundleItemSelectEvent;
import net.minestom.server.event.inventory.InventoryOpenEvent;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientClickWindowPacket;
import net.minestom.server.network.packet.client.play.ClientCloseWindowPacket;
import net.minestom.server.network.packet.client.play.ClientSelectBundleItemPacket;
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket;
import net.minestom.server.network.packet.server.play.SetCursorItemPacket;
import net.minestom.server.network.packet.server.play.SetPlayerInventorySlotPacket;
import net.minestom.server.network.packet.server.play.SetSlotPacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.server.recipe.Recipe;
import net.minestom.server.recipe.RecipeProperty;
import net.minestom.server.utils.inventory.PlayerInventoryUtils;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
public class InventoryIntegrationTest {

    private static final ItemStack MAGIC_STACK = ItemStack.of(Material.DIAMOND, 3);

    @Test
    public void setSlotDuplicateTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        Inventory inventory = new Inventory(InventoryType.CHEST_6_ROW, Component.empty());
        player.openInventory(inventory);
        assertEquals(inventory, player.getOpenInventory());

        var packetTracker = connection.trackIncoming(SetSlotPacket.class);
        inventory.setItemStack(3, MAGIC_STACK);
        packetTracker.assertSingle(slot -> assertEquals(MAGIC_STACK, slot.itemStack())); // Setting a slot should send a packet

        packetTracker = connection.trackIncoming(SetSlotPacket.class);
        inventory.setItemStack(3, MAGIC_STACK);
        packetTracker.assertEmpty(); // Setting the same slot to the same ItemStack should not send another packet

        packetTracker = connection.trackIncoming(SetSlotPacket.class);
        inventory.setItemStack(3, ItemStack.AIR);
        packetTracker.assertSingle(slot -> assertEquals(ItemStack.AIR, slot.itemStack())); // Setting a slot should send a packet
    }

    @Test
    public void setCursorItemDuplicateTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        Inventory inventory = new Inventory(InventoryType.CHEST_6_ROW, Component.empty());
        player.openInventory(inventory);
        assertEquals(inventory, player.getOpenInventory());

        var packetTracker = connection.trackIncoming(SetCursorItemPacket.class);
        player.getInventory().setCursorItem(MAGIC_STACK);
        packetTracker.assertSingle(slot -> assertEquals(MAGIC_STACK, slot.itemStack())); // Setting a slot should send a packet

        packetTracker = connection.trackIncoming(SetCursorItemPacket.class);
        player.getInventory().setCursorItem(MAGIC_STACK);
        packetTracker.assertEmpty(); // Setting the same slot to the same ItemStack should not send another packet

        packetTracker = connection.trackIncoming(SetCursorItemPacket.class);
        player.getInventory().setCursorItem(ItemStack.AIR);
        packetTracker.assertSingle(slot -> assertEquals(ItemStack.AIR, slot.itemStack())); // Setting a slot should send a packet
    }

    @Test
    public void clearInventoryTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        Inventory inventory = new Inventory(InventoryType.CHEST_6_ROW, Component.empty());
        player.openInventory(inventory);
        assertEquals(inventory, player.getOpenInventory());

        var setSlotTracker = connection.trackIncoming(SetSlotPacket.class);
        var setCursorTracker = connection.trackIncoming(SetCursorItemPacket.class);

        inventory.setItemStack(1, MAGIC_STACK);
        inventory.setItemStack(3, MAGIC_STACK);
        inventory.setItemStack(19, MAGIC_STACK);
        inventory.setItemStack(40, MAGIC_STACK);
        player.getInventory().setCursorItem(MAGIC_STACK);

        setSlotTracker.assertCount(4);
        setCursorTracker.assertCount(1);

        setSlotTracker = connection.trackIncoming(SetSlotPacket.class);
        var updateWindowTracker = connection.trackIncoming(WindowItemsPacket.class);
        var equipmentTracker = connection.trackIncoming(EntityEquipmentPacket.class);

        // Perform the clear operation we are testing
        inventory.clear();

        // Make sure not individual SetSlotPackets get sent
        setSlotTracker.assertEmpty();

        // Make sure WindowItemsPacket is empty except for cursor (clearing the player inventory itself clears the cursor)
        updateWindowTracker.assertSingle(windowItemsPacket -> {
            assertEquals(MAGIC_STACK, windowItemsPacket.carriedItem());
            for (ItemStack item : windowItemsPacket.items()) {
                assertEquals(ItemStack.AIR, item);
            }
        });

        // Make sure EntityEquipmentPacket isn't sent (this is an Inventory, not a PlayerInventory)
        equipmentTracker.assertEmpty();
    }

    @Test
    public void clearingPlayerInventoryClearsCursorTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        var setCursorTracker = connection.trackIncoming(SetCursorItemPacket.class);
        player.getInventory().setCursorItem(MAGIC_STACK);
        setCursorTracker.assertCount(1);

        var setSlotTracker = connection.trackIncoming(SetSlotPacket.class);
        var setPlayerSlotTracker = connection.trackIncoming(SetPlayerInventorySlotPacket.class);
        setCursorTracker = connection.trackIncoming(SetCursorItemPacket.class);
        var updateWindowTracker = connection.trackIncoming(WindowItemsPacket.class);
        var equipmentTracker = connection.trackIncoming(EntityEquipmentPacket.class);

        // Perform the clear operation we are testing
        player.getInventory().clear();

        // Make sure no individual set slot/set cursor/set player slot packets get sent
        setSlotTracker.assertEmpty();
        setPlayerSlotTracker.assertEmpty();
        setCursorTracker.assertEmpty();

        // Make sure WindowItemsPacket is empty
        updateWindowTracker.assertSingle(windowItemsPacket -> assertEquals(ItemStack.AIR, windowItemsPacket.carriedItem()));

        // Make sure no EntityEquipmentPacket is sent (nothing was equipped)
        equipmentTracker.assertEmpty();
    }

    @Test
    public void closeInventoryTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        final var inventory = new Inventory(InventoryType.CHEST_1_ROW, "title");
        player.openInventory(inventory);
        assertSame(inventory, player.getOpenInventory());
        player.closeInventory();
        assertNull(player.getOpenInventory());
    }

    @Test
    public void openInventoryOnItemDropFromInventoryClosingTest(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        var listener = env.listen(ItemDropEvent.class);
        final var firstInventory = new Inventory(InventoryType.CHEST_1_ROW, "title");
        player.openInventory(firstInventory);
        assertSame(firstInventory, player.getOpenInventory());
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE));

        listener.followup();
        player.closeInventory();
        assertNull(player.getOpenInventory());

        player.openInventory(firstInventory);
        player.getInventory().setCursorItem(ItemStack.of(Material.STONE));
        final var secondInventory = new Inventory(InventoryType.CHEST_1_ROW, "title");
        listener.followup(event -> event.getPlayer().openInventory(secondInventory));
        player.closeInventory();
        assertSame(secondInventory, player.getOpenInventory());
    }

    @Test
    public void testInnerInventorySlotSending(Env env) {
        // Inner inventory changes are sent along with the open inventory
        // Otherwise, they are sent separately

        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        Inventory inventory = new Inventory(InventoryType.CHEST_6_ROW, Component.empty());
        player.openInventory(inventory);
        assertEquals(inventory, player.getOpenInventory());

        // Ensure that slots not in the inner inventory are sent separately
        var packetTracker = connection.trackIncoming(SetPlayerInventorySlotPacket.class);
        player.getInventory().setItemStack(PlayerInventoryUtils.OFFHAND_SLOT, MAGIC_STACK);
        packetTracker.assertSingle(slot -> {
            assertEquals(40, slot.slot()); // Off hand is slot 40 in player inventory
            assertEquals(MAGIC_STACK, slot.itemStack());
        });

        // Ensure that inner inventory slots are sent as the opened inventory
        packetTracker = connection.trackIncoming(SetPlayerInventorySlotPacket.class);
        player.getInventory().setItemStack(0, MAGIC_STACK); // Test with first inner inventory slot
        packetTracker.assertSingle(slot -> {
            assertEquals(0, slot.slot());
            assertEquals(MAGIC_STACK, slot.itemStack());
        });

        packetTracker = connection.trackIncoming(SetPlayerInventorySlotPacket.class);
        player.getInventory().setItemStack(35, MAGIC_STACK); // Test with last inner inventory slot
        packetTracker.assertSingle(slot -> {
            assertEquals(35, slot.slot());
            assertEquals(MAGIC_STACK, slot.itemStack());
        });
    }

    @Test
    public void testEventNode(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();

        var player = connection.connect(instance, new Pos(0, 42, 0));
        assertEquals(instance, player.getInstance());

        Inventory inventory = new Inventory(InventoryType.CHEST_6_ROW, Component.empty());
        AtomicBoolean called = new AtomicBoolean(false);
        inventory.eventNode().addListener(
                InventoryOpenEvent.class,
                event -> {
                    assertSame(inventory, event.getInventory());
                    called.set(true);
                }
        );

        player.openInventory(inventory);
        assertTrue(called.get(), "InventoryOpenEvent not fired");
    }

    @Test
    public void bundleActivateTestLowerInventory(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        final var inventory = new Inventory(InventoryType.CHEST_6_ROW, "title");
        player.openInventory(inventory);
        // No bundles are set - they might not exist serverside and be sent directly to the client

        var listenerLowerInv = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        player.addPacketToQueue(new ClientSelectBundleItemPacket(inventory.getSize() + 2, 42));
        player.interpretPacketQueue();
        listenerLowerInv.assertSingle(event -> {
            assertEquals(11, event.getSlot());
            assertEquals(player.getInventory(), event.getInventory());
        });
    }

    @Test
    public void bundleActivateTestUpperInventory(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        final var inventory = new Inventory(InventoryType.CHEST_3_ROW, "title"); // size = 27
        player.openInventory(inventory);

        var listener = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        // Window slot 27 (27 + 0) corresponds to player inventory main slot 9 in Minestom
        player.addPacketToQueue(new ClientSelectBundleItemPacket(27, 42));
        player.interpretPacketQueue();

        listener.assertSingle(event -> {
            assertEquals(9, event.getSlot()); // Expected: slot 9 (main inventory slot 9)
            assertEquals(player.getInventory(), event.getInventory());
        });
    }

    @Test
    public void bundleActivateTestNoContainerOpen(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var listener = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        // Window slot 36 corresponds to hotbar slot 0 in Minestom (when openInventory == null)
        player.addPacketToQueue(new ClientSelectBundleItemPacket(36, 42));
        player.interpretPacketQueue();

        listener.assertSingle(event -> {
            assertEquals(0, event.getSlot()); // Expected: slot 0 (hotbar slot 0)
            assertEquals(player.getInventory(), event.getInventory());
        });
    }

    @Test
    public void bundleActivateTestInventorySizeSlot(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var listener = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        // Window 0 has 46 slots, so slot 46 is out of bounds
        player.addPacketToQueue(new ClientSelectBundleItemPacket(46, 42));
        player.interpretPacketQueue();

        listener.assertEmpty();
    }

    @Test
    public void bundleActivateTestInventorySizeSlotContainer(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        final var inventory = new Inventory(InventoryType.CHEST_3_ROW, "title");
        player.openInventory(inventory);

        var listener = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        // The window has 27 container slots followed by 36 player slots, so slot 63 is out of bounds
        player.addPacketToQueue(new ClientSelectBundleItemPacket(63, 42));
        player.interpretPacketQueue();

        listener.assertEmpty();
    }

    @Test
    public void bundleDeselectAfterClosingContainer(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));
        final var inventory = new Inventory(InventoryType.CHEST_6_ROW, "title");
        player.openInventory(inventory);

        var listener = env.trackEvent(InventoryBundleItemSelectEvent.class, EventFilter.PLAYER, player);
        // The client closes the window before deselecting the bundle it was hovering in container slot 47
        player.addPacketToQueue(new ClientCloseWindowPacket(inventory.getWindowId()));
        player.addPacketToQueue(new ClientSelectBundleItemPacket(47, -1));
        player.interpretPacketQueue();

        assertNull(player.getOpenInventory());
        listener.assertEmpty();
    }

    @ParameterizedTest
    @MethodSource("furnaceTypes")
    public void furnaceShiftClickMovesInputIntoInputSlot(InventoryType type, RecipeProperty property, Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, type);
        registerInput(env, property, Material.BEEF);
        player.getInventory().setItemStack(0, ItemStack.of(Material.BEEF));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(0));
        assertEquals(ItemStack.of(Material.BEEF), furnace.getItemStack(0));
    }

    private static Stream<Arguments> furnaceTypes() {
        return Stream.of(
                Arguments.of(InventoryType.FURNACE, RecipeProperty.FURNACE_INPUT),
                Arguments.of(InventoryType.BLAST_FURNACE, RecipeProperty.BLAST_FURNACE_INPUT),
                Arguments.of(InventoryType.SMOKER, RecipeProperty.SMOKER_INPUT));
    }

    @Test
    public void furnaceShiftClickMovesFuelIntoFuelSlot(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        player.getInventory().setItemStack(0, ItemStack.of(Material.COAL));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(0));
        assertEquals(ItemStack.of(Material.COAL), furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickPrefersInputOverFuel(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        registerInput(env, RecipeProperty.FURNACE_INPUT, Material.COAL);
        player.getInventory().setItemStack(0, ItemStack.of(Material.COAL));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.of(Material.COAL), furnace.getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickKeepsInputInPlaceWhenInputSlotIsFull(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        registerInput(env, RecipeProperty.FURNACE_INPUT, Material.COAL);
        furnace.setItemStack(0, ItemStack.of(Material.COAL, 64));
        player.getInventory().setItemStack(0, ItemStack.of(Material.COAL));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.of(Material.COAL), player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(9));
        assertEquals(ItemStack.of(Material.COAL, 64), furnace.getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickKeepsFuelInPlaceWhenFuelSlotIsFull(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        furnace.setItemStack(1, ItemStack.of(Material.COAL, 64));
        player.getInventory().setItemStack(0, ItemStack.of(Material.COAL));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.of(Material.COAL), player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(9));
        assertEquals(ItemStack.of(Material.COAL, 64), furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickLeavesInputRemainderInPlace(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        registerInput(env, RecipeProperty.FURNACE_INPUT, Material.BEEF);
        furnace.setItemStack(0, ItemStack.of(Material.BEEF, 60));
        player.getInventory().setItemStack(0, ItemStack.of(Material.BEEF, 10));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.of(Material.BEEF, 6), player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(9));
        assertEquals(ItemStack.of(Material.BEEF, 64), furnace.getItemStack(0));
    }

    @Test
    public void furnaceShiftClickMovesOtherItemsFromHotbarToMainInventory(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        player.getInventory().setItemStack(0, ItemStack.of(Material.DIAMOND));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(0));
        assertEquals(ItemStack.of(Material.DIAMOND), player.getInventory().getItemStack(9));
        assertEquals(ItemStack.AIR, furnace.getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickMovesOtherItemsFromMainInventoryToHotbar(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        player.getInventory().setItemStack(9, ItemStack.of(Material.DIAMOND));

        shiftClick(player, furnace, 9);

        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(9));
        assertEquals(ItemStack.of(Material.DIAMOND), player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(0));
        assertEquals(ItemStack.AIR, furnace.getItemStack(1));
    }

    @Test
    public void furnaceShiftClickDoesNotEquipArmor(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        player.getInventory().setItemStack(0, ItemStack.of(Material.DIAMOND_HELMET));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.AIR, player.getHelmet());
        assertEquals(ItemStack.of(Material.DIAMOND_HELMET), player.getInventory().getItemStack(9));
    }

    @Test
    public void furnaceShiftClickIgnoresOtherFurnaceInputs(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var furnace = openFurnace(player, InventoryType.FURNACE);
        registerInput(env, RecipeProperty.SMOKER_INPUT, Material.COBBLESTONE);
        player.getInventory().setItemStack(0, ItemStack.of(Material.COBBLESTONE));

        shiftClick(player, furnace, 0);

        assertEquals(ItemStack.AIR, furnace.getItemStack(0));
        assertEquals(ItemStack.of(Material.COBBLESTONE), player.getInventory().getItemStack(9));
    }

    @Test
    public void craftingShiftClickSkipsResultSlot(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var crafting = new Inventory(InventoryType.CRAFTING, "title");
        player.openInventory(crafting);
        player.getInventory().setItemStack(0, ItemStack.of(Material.STONE));

        shiftClick(player, crafting, 0);

        assertEquals(ItemStack.AIR, player.getInventory().getItemStack(0));
        assertEquals(ItemStack.AIR, crafting.getItemStack(0));
        assertEquals(ItemStack.of(Material.STONE), crafting.getItemStack(1));
    }

    @Test
    public void craftingShiftClickUsesNextFreeGridSlot(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 42, 0));
        var crafting = new Inventory(InventoryType.CRAFTING, "title");
        player.openInventory(crafting);
        crafting.setItemStack(1, ItemStack.of(Material.DIRT));
        player.getInventory().setItemStack(0, ItemStack.of(Material.STONE));

        shiftClick(player, crafting, 0);

        assertEquals(ItemStack.AIR, crafting.getItemStack(0));
        assertEquals(ItemStack.of(Material.DIRT), crafting.getItemStack(1));
        assertEquals(ItemStack.of(Material.STONE), crafting.getItemStack(2));
    }

    private static Inventory openFurnace(Player player, InventoryType type) {
        var furnace = new Inventory(type, "title");
        player.openInventory(furnace);
        return furnace;
    }

    private static void registerInput(Env env, RecipeProperty property, Material material) {
        env.process().recipe().addRecipe(new Recipe() {
            @Override
            public Map<RecipeProperty, List<Material>> itemProperties() {
                return Map.of(property, List.of(material));
            }
        });
    }

    private static void shiftClick(Player player, Inventory inventory, int playerSlot) {
        final int windowSlot = PlayerInventoryUtils.convertMinestomSlotToWindowSlot(playerSlot) - 9 + inventory.getInnerSize();
        player.addPacketToQueue(new ClientClickWindowPacket(inventory.getWindowId(), 0, (short) windowSlot, (byte) 0,
                ClientClickWindowPacket.ClickType.QUICK_MOVE, Map.of(), ItemStack.Hash.AIR));
        player.interpretPacketQueue();
    }
}
