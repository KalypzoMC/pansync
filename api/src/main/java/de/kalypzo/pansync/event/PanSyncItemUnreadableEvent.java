package de.kalypzo.pansync.event;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.UnreadableItem;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * This server cannot read a stored item. If it lies in a box or bundle, the event names exactly that item, not the box.
 * Without a replacement the item stays stored, together with the box around it. Main thread, before
 * {@link PanSyncLoadEvent}.
 */
public final class PanSyncItemUnreadableEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UnreadableItem item;
    private @Nullable ItemStack replacement;

    public PanSyncItemUnreadableEvent(Player player, UnreadableItem item) {
        super(player);
        this.item = item;
    }

    public PlayerContainer container() {
        return item.container();
    }

    /** The slot in the container; for an item in a box the slot of the box. */
    public int slot() {
        return item.slot();
    }

    /** The content of the unreadable item as text. */
    public String nbt() {
        return item.nbt();
    }

    public String reason() {
        return item.reason();
    }

    /** The stored bytes of the unreadable item. */
    public byte[] data() {
        return item.data().clone();
    }

    /** Takes the place of the unreadable item, which is gone for good then. */
    public void replaceWith(ItemStack replacement) {
        if (replacement.isEmpty()) throw new IllegalArgumentException("The replacement is empty");
        this.replacement = replacement.clone();
    }

    public @Nullable ItemStack replacement() {
        return replacement;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
