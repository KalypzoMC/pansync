package de.kalypzo.pansync.paper;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.UnreadableItem;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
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

    /** @param rest what one stack may not hold in storage */
    record Encoded(String data, List<Stored> rest) {}

    private ItemCodec() {}

    static String encode(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    static byte[] decode(String text) {
        return Base64.getDecoder().decode(text);
    }

    /** All of an item as storable stacks. */
    static List<Stored> parts(PlayerContainer container, int slot, @Nullable ItemStack item, Logger log) {
        Encoded encoded = encode(container, slot, item, log);
        if (encoded == null) return List.of();
        List<Stored> out = new ArrayList<>(encoded.rest);
        out.addFirst(new Stored(container, slot, decode(encoded.data)));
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
    static @Nullable Encoded encode(PlayerContainer container, int slot, @Nullable ItemStack item, Logger log) {
        if (item == null || item.isEmpty()) return null;
        try {
            List<Stored> rest = new ArrayList<>();
            ItemContainerContents contents = item.getData(DataComponentTypes.CONTAINER);
            if (contents != null && !storable(item.asQuantity(1))) {
                // One bad item must not cost the whole box. Stacks too big for a box are gone here already: Minecraft
                // hands out nothing for them, not even when the box is placed
                log.severe("The " + item.getType() + " in " + container + " slot " + slot + " contains items Minecraft"
                        + " cannot store. They are lost, the rest of the box is saved.");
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
                rest.add(new Stored(container, slot, item.asQuantity(Math.min(MAX_STORED, left)).serializeAsBytes()));
            }
            return new Encoded(encode(first), rest);
        } catch (RuntimeException e) {
            // One item Minecraft itself cannot store must not keep the player from being saved
            log.log(Level.SEVERE, "Minecraft cannot store the item in " + container + " slot " + slot + ": "
                    + item.getType() + " x" + item.getAmount(), e); // the item's own text fails for the same reason
            return null;
        }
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
