package net.minestom.server.command;

import net.minestom.server.command.builder.arguments.minecraft.ArgumentItemStack;
import net.minestom.server.command.builder.exception.ArgumentSyntaxException;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
public class ArgumentItemStackIntegrationTest {

    private static final ArgumentItemStack ARGUMENT = new ArgumentItemStack("item");

    private static ItemStack parse(String input) {
        return ARGUMENT.parse(null, input);
    }

    @Test
    void removesDefaultComponent(Env env) {
        assertTrue(ItemStack.of(Material.COOKED_BEEF).has(DataComponents.CONSUMABLE));

        ItemStack item = parse("cooked_beef[!consumable]");
        assertEquals(Material.COOKED_BEEF, item.material());
        assertFalse(item.has(DataComponents.CONSUMABLE));
    }

    @Test
    void removesDefaultComponentWithNamespace(Env env) {
        ItemStack item = parse("cooked_beef[!minecraft:consumable]");
        assertEquals(Material.COOKED_BEEF, item.material());
        assertFalse(item.has(DataComponents.CONSUMABLE));
    }

    @Test
    void combinesComponentRemovalAndAssignmentInEitherOrder(Env env) {
        ItemStack removeFirst = parse("cooked_beef[!consumable,max_stack_size=16]");
        assertEquals(Material.COOKED_BEEF, removeFirst.material());
        assertFalse(removeFirst.has(DataComponents.CONSUMABLE));
        assertEquals(16, removeFirst.get(DataComponents.MAX_STACK_SIZE));

        ItemStack setFirst = parse("cooked_beef[max_stack_size=16,!consumable]");
        assertEquals(Material.COOKED_BEEF, setFirst.material());
        assertFalse(setFirst.has(DataComponents.CONSUMABLE));
        assertEquals(16, setFirst.get(DataComponents.MAX_STACK_SIZE));
    }

    @Test
    void rejectsUnknownRemovedComponent(Env env) {
        ArgumentSyntaxException ex = assertThrows(ArgumentSyntaxException.class,
                () -> parse("cooked_beef[!nonexistent]"));
        assertEquals(ArgumentItemStack.INVALID_COMPONENT, ex.getErrorCode());
    }

    @Test
    void rejectsValueOnRemovedComponent(Env env) {
        assertThrows(ArgumentSyntaxException.class,
                () -> parse("cooked_beef[!consumable=1]"));
    }

    @Test
    void allowsEmptyComponentBrackets(Env env) {
        ItemStack item = parse("cooked_beef[]");
        assertEquals(ItemStack.of(Material.COOKED_BEEF), item);
    }
}
