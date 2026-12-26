package de.kalypzo.pansync.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * The player is loaded: from now on they belong to this server, inventory and values are binding. Main thread.
 */
public final class PanSyncReadyEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public PanSyncReadyEvent(Player player) {
        super(player);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
