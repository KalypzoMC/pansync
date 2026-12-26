package de.kalypzo.pansync.paper.session;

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

    private final Player player;

    Leftovers(Player player) {
        this.player = player;
    }

    /** Takes them away. */
    List<ItemStack> remove() {
        List<ItemStack> found = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.isEmpty()) {
            found.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        Integer result = INPUTS.get(top.getType());
        if (result != null && ofPlayer(top)) {
            for (int slot = 0; slot < top.getSize(); slot++) {
                ItemStack item = slot == result ? null : top.getItem(slot);
                if (item == null || item.isEmpty()) continue;
                found.add(item.clone());
                top.setItem(slot, null);
            }
        }
        return found;
    }

    /**
     * For a save while the player goes on playing.
     * shortcut: without anvils, workbenches and the like, because plugins use those as menus and what lies in them may
     * be a button; matters only for a hard crash while something lies in there
     */
    List<ItemStack> look() {
        List<ItemStack> found = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.isEmpty()) found.add(cursor);
        Inventory top = player.getOpenInventory().getTopInventory();
        for (int slot = 1; top.getType() == InventoryType.CRAFTING && slot < top.getSize(); slot++) {
            ItemStack item = top.getItem(slot);
            if (item != null && !item.isEmpty()) found.add(item);
        }
        return found;
    }

    /** Without a location it is a window a plugin made up, only what lies before a trader is the player's even then. */
    private static boolean ofPlayer(Inventory top) {
        return top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.MERCHANT || top.getLocation() != null;
    }

    /** Puts them into the inventory. @return what found no room there */
    List<ItemStack> collect() {
        List<ItemStack> found = remove();
        List<ItemStack> withoutRoom = new ArrayList<>();
        for (ItemStack item : found) withoutRoom.addAll(player.getInventory().addItem(item).values());
        return withoutRoom;
    }
}
