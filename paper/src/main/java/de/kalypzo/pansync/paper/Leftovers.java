package de.kalypzo.pansync.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Items that belong to the player but are not in the inventory: on the cursor and in crafting fields. When a player
 * leaves, the server would drop them on the ground after the last save.
 */
final class Leftovers {

    /** Menus whose input goes back to the player, with their result slot, which does not exist yet. */
    private static final Map<InventoryType, Integer> INPUTS = Map.ofEntries(
            Map.entry(InventoryType.CRAFTING, 0), Map.entry(InventoryType.WORKBENCH, 0),
            Map.entry(InventoryType.ANVIL, 2), Map.entry(InventoryType.GRINDSTONE, 2),
            Map.entry(InventoryType.CARTOGRAPHY, 2), Map.entry(InventoryType.MERCHANT, 2),
            Map.entry(InventoryType.LOOM, 3), Map.entry(InventoryType.SMITHING, 3),
            Map.entry(InventoryType.STONECUTTER, 1), Map.entry(InventoryType.ENCHANTING, -1),
            Map.entry(InventoryType.BEACON, -1));

    private Leftovers() {}

    /** Puts them into the inventory. @return what found no room there */
    static List<ItemStack> collect(Player player) {
        List<ItemStack> found = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.isEmpty()) {
            found.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        Integer result = INPUTS.get(top.getType());
        // Without a location it is a window a plugin made up, its items are not the player's
        if (result != null && (top.getType() == InventoryType.CRAFTING || top.getLocation() != null)) {
            for (int slot = 0; slot < top.getSize(); slot++) {
                ItemStack item = slot == result ? null : top.getItem(slot);
                if (item == null || item.isEmpty()) continue;
                found.add(item.clone());
                top.setItem(slot, null);
            }
        }
        List<ItemStack> homeless = new ArrayList<>();
        for (ItemStack item : found) homeless.addAll(player.getInventory().addItem(item).values());
        return homeless;
    }
}
