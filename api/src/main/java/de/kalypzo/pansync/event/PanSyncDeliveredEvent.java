package de.kalypzo.pansync.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/** An item from {@link de.kalypzo.pansync.PanSync#give} moved into the inventory. Main thread. */
public final class PanSyncDeliveredEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String key;
    private final ItemStack item;

    public PanSyncDeliveredEvent(Player player, String key, ItemStack item) {
        super(player);
        this.key = key;
        this.item = item;
    }

    /** The key the item was given with. */
    public String key() {
        return key;
    }

    /** A copy of the item. */
    public ItemStack item() {
        return item.clone();
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
