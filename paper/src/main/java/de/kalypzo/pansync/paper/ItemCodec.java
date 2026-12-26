package de.kalypzo.pansync.paper;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.UnreadableItem;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** Items as text. Each slot is stored on its own, so that a broken item never affects another one. */
final class ItemCodec {

    /** Minecraft refuses to store more in one stack, plugins can create it nevertheless. */
    private static final int MAX_STORED = 99;

    /** Why an item cannot be read completely. */
    static final class UnreadableException extends Exception {
        UnreadableException(String message) {
            super(message);
        }
    }

    /** An item in stored form. */
    record Stored(PlayerContainer container, int slot, byte[] data) {

        UnreadableItem describe(CompoundBinaryTag item, String reason) {
            return new UnreadableItem(container, slot, ItemNbt.text(item), ItemNbt.bytes(item), reason);
        }
    }

    /** @param rest what did not fit into its slot because of a stack that is too large */
    record Encoded(String slots, List<Stored> rest) {}

    private ItemCodec() {}

    static String encode(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    static byte[] decode(String text) {
        return Base64.getDecoder().decode(text);
    }

    static Encoded encode(PlayerContainer container, @Nullable ItemStack[] items, Logger log) {
        StringBuilder slots = new StringBuilder();
        List<Stored> rest = new ArrayList<>();
        for (int slot = 0; slot < items.length; slot++) {
            ItemStack item = items[slot];
            if (item == null || item.isEmpty()) continue;
            try {
                byte[] first = item.asQuantity(Math.min(MAX_STORED, item.getAmount())).serializeAsBytes();
                for (int left = item.getAmount() - MAX_STORED; left > 0; left -= MAX_STORED) {
                    rest.add(new Stored(container, slot, item.asQuantity(Math.min(MAX_STORED, left)).serializeAsBytes()));
                }
                if (!slots.isEmpty()) slots.append(';');
                slots.append(slot).append(':').append(encode(first));
            } catch (RuntimeException e) {
                // One item Minecraft itself cannot store must not keep the player from being saved
                log.log(Level.SEVERE, "Minecraft cannot store the item in " + container + " slot " + slot + ": " + item, e);
            }
        }
        return new Encoded(slots.toString(), rest);
    }

    static List<Stored> slots(PlayerContainer container, @Nullable String text) {
        List<Stored> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String entry : text.split(";")) {
            int colon = entry.indexOf(':');
            out.add(new Stored(container, Integer.parseInt(entry.substring(0, colon)), decode(entry.substring(colon + 1))));
        }
        return out;
    }

    static String encode(List<Stored> items) {
        StringBuilder out = new StringBuilder();
        for (Stored item : items) {
            if (!out.isEmpty()) out.append(';');
            out.append(item.container).append(':').append(item.slot).append(':').append(encode(item.data));
        }
        return out.toString();
    }

    static List<Stored> list(@Nullable String text) {
        List<Stored> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String entry : text.split(";")) {
            String[] parts = entry.split(":");
            out.add(new Stored(PlayerContainer.valueOf(parts[0]), Integer.parseInt(parts[1]), decode(parts[2])));
        }
        return out;
    }

    /** Never returns an item that misses something the bytes contain. */
    static ItemStack read(byte[] data, int serverVersion) throws UnreadableException {
        ItemStack item;
        CompoundBinaryTag stored;
        CompoundBinaryTag again;
        try {
            stored = ItemNbt.parse(data);
            item = ItemStack.deserializeBytes(data);
            again = ItemNbt.parse(item.serializeAsBytes());
        } catch (Exception e) {
            throw new UnreadableException(ItemNbt.reason(e));
        }
        // An older item is rebuilt by Minecraft on purpose, there a difference says nothing
        if (stored.getInt(ItemNbt.VERSION) == serverVersion && !ItemNbt.same(stored, again)) {
            throw new UnreadableException("Something of the item gets lost here");
        }
        return item;
    }
}
