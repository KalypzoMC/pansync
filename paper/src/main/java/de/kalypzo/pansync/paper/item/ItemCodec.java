package de.kalypzo.pansync.paper.item;

import de.kalypzo.pansync.PlayerContainer;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Items as text. Each slot is stored on its own, so that a broken item never affects another one. */
public final class ItemCodec {

    /** Minecraft refuses to store more in one stack, plugins can create it nevertheless. */
    private static final int MAX_STORED = 99;

    private ItemCodec() {}

    public static String encode(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    public static byte[] decode(String text) {
        return Base64.getDecoder().decode(text);
    }

    /** All of an item as storable stacks. */
    public static List<StoredItem> parts(PlayerContainer container, int slot, @Nullable ItemStack item, Logger log) {
        EncodedItem encoded = encode(container, slot, item, log);
        if (encoded == null) return List.of();
        List<StoredItem> out = new ArrayList<>(encoded.rest());
        out.addFirst(new StoredItem(container, slot, decode(encoded.data())));
        return out;
    }

    private static boolean storable(ItemStack item) {
        try {
            item.serializeAsBytes();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code null} for an empty slot. */
    public static @Nullable EncodedItem encode(PlayerContainer container, int slot, @Nullable ItemStack item, Logger log) {
        if (item == null || item.isEmpty()) return null;
        try {
            List<StoredItem> rest = new ArrayList<>();
            ItemContainerContents contents = item.getData(DataComponentTypes.CONTAINER);
            if (contents != null && !storable(item.asQuantity(1))) {
                // One bad item must not cost the whole box. A stack too big for the box is gone here already: Minecraft
                // hands out nothing for it
                log.error("The {} in {} slot {} contains items Minecraft cannot store. They are lost, the rest of the box is"
                        + " saved.", item.getType(), container, slot);
                List<ItemStack> inside = new ArrayList<>(contents.contents());
                for (int i = 0; i < inside.size(); i++) {
                    ItemStack inner = inside.get(i);
                    if (inner.isEmpty() || storable(inner)) continue;
                    rest.addAll(parts(container, slot, inner, log));
                    inside.set(i, ItemStack.empty());
                }
                item = item.clone();
                item.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(inside));
            }
            byte[] first = item.asQuantity(Math.min(MAX_STORED, item.getAmount())).serializeAsBytes();
            for (int left = item.getAmount() - MAX_STORED; left > 0; left -= MAX_STORED) {
                rest.add(new StoredItem(container, slot, item.asQuantity(Math.min(MAX_STORED, left)).serializeAsBytes()));
            }
            return new EncodedItem(encode(first), rest);
        } catch (RuntimeException e) {
            // One item Minecraft itself cannot store must not keep the player from being saved
            log.error("Minecraft cannot store the item in {} slot {}: {} x{}", container, slot, item.getType(),
                    item.getAmount(), e); // the item's own text fails for the same reason
            return null;
        }
    }

    public static List<StoredItem> slots(PlayerContainer container, @Nullable String text) {
        List<StoredItem> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String entry : text.split(";")) {
            int colon = entry.indexOf(':');
            out.add(new StoredItem(container, Integer.parseInt(entry.substring(0, colon)), decode(entry.substring(colon + 1))));
        }
        return out;
    }

    public static String encode(List<StoredItem> items) {
        StringBuilder out = new StringBuilder();
        for (StoredItem item : items) {
            if (!out.isEmpty()) out.append(';');
            out.append(item.container()).append(':').append(item.slot()).append(':').append(encode(item.data()));
        }
        return out.toString();
    }

    public static List<StoredItem> list(@Nullable String text) {
        List<StoredItem> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String entry : text.split(";")) {
            String[] parts = entry.split(":");
            out.add(new StoredItem(PlayerContainer.valueOf(parts[0]), Integer.parseInt(parts[1]), decode(parts[2])));
        }
        return out;
    }

    /** Never returns an item that misses something the bytes contain. */
    public static ItemStack read(byte[] data, int serverVersion) throws UnreadableItemException {
        ItemStack item;
        CompoundBinaryTag stored;
        CompoundBinaryTag again;
        try {
            stored = ItemNbt.parse(data);
            item = ItemStack.deserializeBytes(data);
            again = ItemNbt.parse(item.serializeAsBytes());
        } catch (Exception e) {
            throw new UnreadableItemException(ItemNbt.reason(e));
        }
        // An older item is rebuilt by Minecraft on purpose, there a difference says nothing
        if (stored.getInt(ItemNbt.VERSION) == serverVersion && !ItemNbt.same(stored, again)) {
            throw new UnreadableItemException("Something of the item gets lost here");
        }
        return item;
    }
}
