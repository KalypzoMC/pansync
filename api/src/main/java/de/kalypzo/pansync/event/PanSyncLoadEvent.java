package de.kalypzo.pansync.event;

import de.kalypzo.pansync.PanSyncItems;
import java.util.function.UnaryOperator;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The stored items were read and go into the player next. The place to bring old items up to date. The player still
 * holds nothing: do not touch the inventory here, use {@link PanSyncReadyEvent} for that. Main thread.
 */
public final class PanSyncLoadEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final @Nullable ItemStack[][] containers;

    /** @param containers the arrays that are applied afterwards */
    public PanSyncLoadEvent(Player player, @Nullable ItemStack[]... containers) {
        super(player);
        this.containers = containers;
    }

    /**
     * Applies {@code fn} to every item in inventory and ender chest, also inside boxes and bundles, see
     * {@link PanSyncItems#update}.
     */
    public void updateItems(UnaryOperator<ItemStack> fn) {
        for (@Nullable ItemStack[] items : containers) {
            for (int i = 0; i < items.length; i++) {
                ItemStack item = items[i];
                if (item != null) items[i] = PanSyncItems.update(item, fn);
            }
        }
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
