package net.minestom.server.event.player;

import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;
import net.minestom.server.event.trait.PlayerInstanceEvent;
import net.minestom.server.network.packet.client.play.ClientSetTestBlockPacket.TestBlockMode;

/**
 * Called when a player updates a test block.
 */
public class PlayerSetTestBlockEvent implements PlayerInstanceEvent, CancellableEvent {

    private final Player player;
    private final BlockVec blockPosition;
    private final TestBlockMode mode;
    private final String message;

    private boolean cancelled;

    public PlayerSetTestBlockEvent(Player player, BlockVec blockPosition,
                                   TestBlockMode mode, String message) {
        this.player = player;
        this.blockPosition = blockPosition;
        this.mode = mode;
        this.message = message;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public BlockVec getBlockPosition() {
        return blockPosition;
    }

    /**
     * Gets the new mode of the test block.
     */
    public TestBlockMode getMode() {
        return mode;
    }

    /**
     * Gets thew new message configured for the test block.
     *
     * <p>The client sends this value even when the message input field
     * is hidden in the test block menu. In this case, it retains the previously
     * entered value, or sends an empty string if nothing was entered.
     */
    public String getMessage() {
        return message;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }
}