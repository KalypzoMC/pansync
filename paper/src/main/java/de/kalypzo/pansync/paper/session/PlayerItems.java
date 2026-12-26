package de.kalypzo.pansync.paper.session;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.PlayerState;
import de.kalypzo.pansync.UnreadableItem;
import de.kalypzo.pansync.event.PanSyncItemUnreadableEvent;
import de.kalypzo.pansync.event.PanSyncLoadEvent;
import de.kalypzo.pansync.paper.item.EncodedItem;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.ItemNbt;
import de.kalypzo.pansync.paper.item.StoredItem;
import de.kalypzo.pansync.paper.item.UnreadableItemException;
import de.kalypzo.pansync.paper.storage.Fields;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Inventory and ender chest of one player, including the items this server cannot show. Main thread. */
public final class PlayerItems {

    private static final int MAIN_SLOTS = 36; // behind them are armour and off hand

    /**
     * The items as they were when they were turned into bytes. An unchanged item keeps its bytes: Minecraft would
     * arrange the same content differently every time.
     */
    private record Known(@Nullable ItemStack[] items, @Nullable EncodedItem[] encoded) {}

    private final Player player;
    private final Leftovers leftovers;
    private final Logger log;
    private final int version;
    private final Map<PlayerContainer, Known> known = new EnumMap<>(PlayerContainer.class);
    /** Stays stored: unreadable here, or there was no room. */
    private List<StoredItem> stillStored = new ArrayList<>();

    PlayerItems(Player player, Leftovers leftovers, int version, Logger log) {
        this.player = player;
        this.leftovers = leftovers;
        this.version = version;
        this.log = log;
    }

    /** How many items the player cannot see here. */
    int hiddenCount() {
        return stillStored.size();
    }

    private Inventory inventory(PlayerContainer container) {
        return container == PlayerContainer.INVENTORY ? player.getInventory() : player.getEnderChest();
    }

    // ---------- load ----------

    void load(Map<String, String> values) {
        Map<PlayerContainer, @Nullable ItemStack[]> loaded = new EnumMap<>(PlayerContainer.class);
        List<StoredItem> unplaced = new ArrayList<>(ItemCodec.list(values.get(Fields.UNREADABLE)));
        for (PlayerContainer container : PlayerContainer.values()) {
            @Nullable ItemStack[] items = new ItemStack[inventory(container).getSize()];
            loaded.put(container, items);
            @Nullable EncodedItem[] encoded = new EncodedItem[items.length];
            for (StoredItem stored : ItemCodec.slots(container, values.get(field(container)))) {
                try {
                    if (stored.slot() >= items.length) throw new UnreadableItemException("There is no such slot here");
                    items[stored.slot()] = lift(stored);
                    encoded[stored.slot()] = new EncodedItem(ItemCodec.encode(stored.data()), List.of());
                } catch (UnreadableItemException e) {
                    unplaced.add(stored);
                }
            }
            known.put(container, new Known(copy(items), encoded));
        }
        stillStored = new ArrayList<>();
        List<Readable> displaced = new ArrayList<>();
        for (StoredItem stored : unplaced) {
            Readable item = read(stored);
            if (item == null) stillStored.add(stored);
            else if (!put(item.item, loaded.get(stored.container()), stored.slot(), stored.slot() + 1)) displaced.add(item);
        }
        // Only now, so that nobody takes the slot of another one
        for (Readable item : displaced) {
            @Nullable ItemStack[] items = loaded.get(item.stored.container());
            if (!put(item.item, items, 0, Math.min(items.length, MAIN_SLOTS))) stillStored.add(item.stored);
        }

        Bukkit.getPluginManager().callEvent(new PanSyncLoadEvent(player, loaded.get(PlayerContainer.INVENTORY),
                loaded.get(PlayerContainer.ENDER_CHEST)));
        loaded.forEach((container, items) -> inventory(container).setContents(items));
        player.updateInventory();
    }

    /** An older item was unreadable where the player was before, so nobody has compared it yet. */
    private ItemStack lift(StoredItem stored) throws UnreadableItemException {
        ItemStack item = ItemCodec.read(stored.data(), version);
        try {
            CompoundBinaryTag before = ItemNbt.parse(stored.data());
            if (before.getInt(ItemNbt.VERSION) == version) return item;
            List<String> lost = ItemNbt.lost(before, ItemNbt.parse(item.serializeAsBytes()));
            if (!lost.isEmpty()) {
                log.warn("Minecraft changed an old item of {} in {} slot {}: {}, before: {}", player.getName(),
                        stored.container(), stored.slot(), lost, ItemCodec.encode(stored.data()));
            }
        } catch (IOException e) {
            throw new UnreadableItemException(ItemNbt.reason(e));
        }
        return item;
    }

    private record Readable(StoredItem stored, ItemStack item) {}

    /** {@code null}: it stays stored as it is. */
    private @Nullable Readable read(StoredItem stored) {
        try {
            return new Readable(stored, lift(stored));
        } catch (UnreadableItemException e) {
            CompoundBinaryTag rescued = rescue(stored, e.getMessage());
            if (rescued == null) return null;
            StoredItem fixed = new StoredItem(stored.container(), stored.slot(), ItemNbt.bytes(rescued));
            return new Readable(fixed, ItemStack.deserializeBytes(fixed.data())); // the rescue has just read it
        }
    }

    /** Into the first free slot of the range. */
    static boolean put(ItemStack item, @Nullable ItemStack[] items, int from, int to) {
        for (int slot = from; slot < Math.min(to, items.length); slot++) {
            if (items[slot] != null) continue;
            items[slot] = item;
            return true;
        }
        return false;
    }

    private @Nullable CompoundBinaryTag rescue(StoredItem stored, String reason) {
        CompoundBinaryTag item;
        try {
            item = ItemNbt.parse(stored.data());
        } catch (Exception e) {
            log.error("Damaged bytes in {} slot {} of {}, they stay stored: {}", stored.container(), stored.slot(),
                    player.getName(), ItemNbt.reason(e));
            return null;
        }
        return ItemNbt.rescue(item, reason,
                tag -> ItemNbt.parse(ItemCodec.read(ItemNbt.bytes(tag), version).serializeAsBytes()),
                (broken, why) -> {
                    UnreadableItem unreadable = stored.describe(broken, why);
                    PanSyncItemUnreadableEvent event = new PanSyncItemUnreadableEvent(player, unreadable);
                    Bukkit.getPluginManager().callEvent(event);
                    ItemStack replacement = event.replacement();
                    log.warn("Unreadable item of {} in {} slot {}, {}: {}, {}", player.getName(), stored.container(),
                            stored.slot(), replacement == null ? "it stays stored" : "a plugin replaced it",
                            broken.getString("id"), why);
                    try {
                        return replacement == null ? null : ItemNbt.parse(replacement.serializeAsBytes());
                    } catch (Exception e) {
                        log.warn("The replacement cannot be stored: {}", ItemNbt.reason(e));
                        return null;
                    }
                });
    }

    // ---------- save ----------

    void capture(Map<String, String> out) {
        List<StoredItem> hidden = new ArrayList<>(stillStored);
        for (PlayerContainer container : PlayerContainer.values()) {
            @Nullable ItemStack[] now = inventory(container).getContents();
            Known last = known.computeIfAbsent(container,
                    c -> new Known(new ItemStack[now.length], new EncodedItem[now.length]));
            StringBuilder text = new StringBuilder();
            for (int slot = 0; slot < now.length; slot++) {
                ItemStack item = now[slot] == null || now[slot].isEmpty() ? null : now[slot];
                if (!Objects.equals(last.items[slot], item)) {
                    last.items[slot] = item == null ? null : item.clone();
                    last.encoded[slot] = ItemCodec.encode(container, slot, item, log);
                }
                EncodedItem encoded = last.encoded[slot];
                if (encoded == null) continue;
                if (!text.isEmpty()) text.append(';');
                text.append(slot).append(':').append(encoded.data());
                hidden.addAll(encoded.rest());
            }
            out.put(field(container), text.toString());
        }
        // Only regular saves find something here. After a crash it goes into a free slot
        for (ItemStack item : leftovers.look()) {
            hidden.addAll(ItemCodec.parts(PlayerContainer.INVENTORY, 0, item, log));
        }
        out.put(Fields.UNREADABLE, ItemCodec.encode(hidden));
    }

    private static String field(PlayerContainer container) {
        return container == PlayerContainer.INVENTORY ? Fields.INVENTORY : Fields.ENDER_CHEST;
    }

    static @Nullable ItemStack[] copy(@Nullable ItemStack[] items) {
        @Nullable ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            ItemStack item = items[i];
            out[i] = item == null || item.isEmpty() ? null : item.clone();
        }
        return out;
    }

    static boolean same(@Nullable ItemStack[] a, @Nullable ItemStack[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) {
            ItemStack x = a[i] == null || a[i].isEmpty() ? null : a[i];
            ItemStack y = b[i] == null || b[i].isEmpty() ? null : b[i];
            if (!Objects.equals(x, y)) return false;
        }
        return true;
    }

    // ---------- gifts ----------

    /** Whether all of it fits into the main slots. */
    static boolean fits(PlayerInventory inventory, ItemStack item) {
        int room = 0;
        for (ItemStack slot : inventory.getStorageContents()) {
            if (slot == null || slot.isEmpty()) room += item.getMaxStackSize();
            else if (slot.isSimilar(item)) room += Math.max(0, slot.getMaxStackSize() - slot.getAmount());
        }
        return room >= item.getAmount();
    }

    // ---------- reading only ----------

    /** Without a player and without events. Any thread. */
    public static PlayerState state(Map<String, String> values, int version) {
        Map<PlayerContainer, @Nullable ItemStack[]> items = new EnumMap<>(PlayerContainer.class);
        items.put(PlayerContainer.INVENTORY, new ItemStack[43]);
        items.put(PlayerContainer.ENDER_CHEST, new ItemStack[27]);
        List<UnreadableItem> unreadable = new ArrayList<>();
        List<StoredItem> all = new ArrayList<>(ItemCodec.slots(PlayerContainer.INVENTORY, values.get(Fields.INVENTORY)));
        all.addAll(ItemCodec.slots(PlayerContainer.ENDER_CHEST, values.get(Fields.ENDER_CHEST)));
        all.addAll(ItemCodec.list(values.get(Fields.UNREADABLE)));
        for (StoredItem stored : all) {
            @Nullable ItemStack[] slots = Objects.requireNonNull(items.get(stored.container()));
            try {
                if (stored.slot() >= slots.length || slots[stored.slot()] != null) {
                    throw new UnreadableItemException("There was no room for it");
                }
                slots[stored.slot()] = ItemCodec.read(stored.data(), version);
            } catch (UnreadableItemException e) {
                String nbt;
                try {
                    nbt = ItemNbt.text(ItemNbt.parse(stored.data()));
                } catch (java.io.IOException damaged) {
                    nbt = "";
                }
                unreadable.add(new UnreadableItem(stored.container(), stored.slot(), nbt, stored.data(), e.getMessage()));
            }
        }
        return new State(Objects.requireNonNull(items.get(PlayerContainer.INVENTORY)),
                Objects.requireNonNull(items.get(PlayerContainer.ENDER_CHEST)), List.copyOf(unreadable));
    }

    private record State(@Nullable ItemStack[] inventory, @Nullable ItemStack[] enderChest,
                         List<UnreadableItem> unreadable) implements PlayerState {
        @Override
        public @Nullable ItemStack[] inventory() {
            return copy(inventory);
        }

        @Override
        public @Nullable ItemStack[] enderChest() {
            return copy(enderChest);
        }
    }
}
