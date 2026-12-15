package net.minestom.server.command.builder.condition;

import net.minestom.server.command.CommandSender;
import org.jetbrains.annotations.Nullable;

/**
 * Used to know if the {@link CommandSender} is allowed to run the command or a specific syntax.
 */
@FunctionalInterface
public interface CommandCondition {

    /**
     * Checks whether the sender can use the command or syntax.
     * <p>
     * A null {@code commandString} means this is an access check, which decides whether the command or
     * syntax appears in the sender's command tree and tab completion. Access checks run whenever a commands
     * packet is built for a player and whenever the sender requests suggestions, so they should not warn
     * the sender.
     * <p>
     * A non-null {@code commandString} means the sender is executing the command, and it holds the command
     * input being executed. You should warn the sender (for example by sending a message) when the
     * condition fails.
     *
     * @param sender        the sender of the command
     * @param commandString the command input being executed, or null for an access check
     * @return true if the sender can use the command, false otherwise
     */
    boolean canUse(CommandSender sender, @Nullable String commandString);
}
