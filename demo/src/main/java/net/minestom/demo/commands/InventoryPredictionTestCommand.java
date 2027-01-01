package net.minestom.demo.commands;

import net.kyori.adventure.text.Component;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.entity.Player;
import net.minestom.server.inventory.Inventory;
import net.minestom.server.inventory.InventoryType;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

import static net.minestom.server.command.builder.arguments.ArgumentType.Literal;

public class InventoryPredictionTestCommand extends Command {

    public InventoryPredictionTestCommand() {
        super("inventoryprediction");
        setDefaultExecutor((sender, _) -> setupContainer(sender));
        addSyntax((sender, _) -> setupCraftingGrid(sender), Literal("grid"));
        addSyntax((sender, _) -> setupCraftingResult(sender), Literal("crafting"));
    }

    private static void prepareInventory(Player player) {
        player.getInventory().clear();
    }

    private static void setupContainer(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Player only"));
            return;
        }
        prepareInventory(player);
        Inventory testInventory = new Inventory(InventoryType.CRAFTING, Component.text("Shift-click prediction test"));
        testInventory.setItemStack(0, ItemStack.of(Material.DIAMOND, 64));
        player.openInventory(testInventory);
        player.sendMessage(Component.text(
                "Shift-click the 64 diamonds in the crafting table output slot into an empty inventory."
        ));
    }

    private static void setupCraftingGrid(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Player only"));
            return;
        }
        prepareInventory(player);
        Inventory testInventory = new Inventory(InventoryType.CRAFTING, Component.text("Shift-click prediction test"));
        testInventory.setItemStack(1, ItemStack.of(Material.DIAMOND, 64));
        player.openInventory(testInventory);
        player.sendMessage(Component.text(
                "Shift-click the 64 diamonds in the crafting grid into an empty inventory."
        ));
    }

    private static void setupCraftingResult(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Player only"));
            return;
        }
        prepareInventory(player);
        player.getInventory().setItemStack(36, ItemStack.of(Material.DIAMOND, 64));
        player.sendMessage(Component.text(
                "Open your inventory (E) and shift-click the crafting result slot (64 diamonds)."
        ));
    }
}
