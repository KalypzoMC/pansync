package de.kalypzo.pansync;

import java.util.List;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** A saved state, read only: changing the returned copies changes nothing. */
public interface PlayerState {

    /** Copies in Bukkit's slot order, {@code null} where a slot is empty. */
    @Nullable ItemStack[] inventory();

    /** Copies in Bukkit's slot order, {@code null} where a slot is empty. */
    @Nullable ItemStack[] enderChest();

    /** Items this server cannot turn into an {@link ItemStack}. They are missing in the arrays. */
    List<UnreadableItem> unreadable();
}
