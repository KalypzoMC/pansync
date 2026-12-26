package de.kalypzo.pansync.paper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.IntBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import org.jspecify.annotations.Nullable;

/** Paper's item bytes as NBT: finds out whether something got lost, and which item in a box cannot be read. */
final class ItemNbt {

    static final String VERSION = "DataVersion";
    private static final String COMPONENTS = "components";
    private static final String CONTAINER = "minecraft:container";
    /** Components that are plain lists of items. */
    private static final List<String> ITEM_LISTS = List.of("minecraft:bundle_contents", "minecraft:charged_projectiles");
    private static final TagStringIO TEXT = TagStringIO.builder().emitHeterogeneousLists(true).build();

    /** Reads an item on this server and returns it in the form of the current version. */
    @FunctionalInterface
    interface Reader {
        CompoundBinaryTag read(CompoundBinaryTag item) throws Exception;
    }

    /** Asked for each unreadable item; {@code null} keeps it. */
    @FunctionalInterface
    interface Replacer {
        @Nullable CompoundBinaryTag replace(CompoundBinaryTag item, String reason);
    }

    private ItemNbt() {}

    static CompoundBinaryTag parse(byte[] bytes) throws IOException {
        return BinaryTagIO.unlimitedReader().read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP);
    }

    static byte[] bytes(CompoundBinaryTag tag) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            BinaryTagIO.writer().write(tag, out, BinaryTagIO.Compression.GZIP);
        } catch (IOException e) {
            throw new IllegalStateException(e); // memory only
        }
        return out.toByteArray();
    }

    static String text(CompoundBinaryTag tag) {
        try {
            return TEXT.asString(tag);
        } catch (IOException e) {
            throw new IllegalStateException(e); // memory only
        }
    }

    /** Whether both say the same about an item, no matter in which order. */
    static boolean same(@Nullable BinaryTag a, @Nullable BinaryTag b) {
        if (a instanceof CompoundBinaryTag x && b instanceof CompoundBinaryTag y) {
            if (!x.keySet().equals(y.keySet())) return false;
            for (String key : x.keySet()) {
                boolean unordered = key.equals("hidden_components"); // a set in Minecraft
                if (!(unordered ? elements(x.get(key)).equals(elements(y.get(key))) : same(x.get(key), y.get(key)))) {
                    return false;
                }
            }
            return true;
        }
        if (a instanceof ListBinaryTag x && b instanceof ListBinaryTag y) {
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) if (!same(x.get(i), y.get(i))) return false;
            return true;
        }
        return a != null && a.equals(b);
    }

    private static Set<BinaryTag> elements(@Nullable BinaryTag tag) {
        Set<BinaryTag> out = new HashSet<>();
        if (tag instanceof ListBinaryTag list) list.forEach(out::add);
        return out;
    }

    /** An item directly inside another one. {@code at} is the slot in a container, otherwise the index in the list. */
    private record Child(String component, int at, CompoundBinaryTag item) {}

    /**
     * Asks {@code replacer} for every item in {@code item} that cannot be read, or for {@code item} itself.
     *
     * @return the item with all replacements, readable, or {@code null} if it has to stay stored as it is
     */
    static @Nullable CompoundBinaryTag rescue(CompoundBinaryTag item, String reason, Reader reader, Replacer replacer) {
        List<Child> broken = new ArrayList<>();
        List<String> reasons = new ArrayList<>();
        for (Child child : children(item)) {
            try {
                reader.read(child.item);
            } catch (Exception e) {
                broken.add(child);
                reasons.add(reason(e));
            }
        }
        if (broken.isEmpty()) return replacer.replace(item, reason);

        CompoundBinaryTag rest;
        try {
            // Also lifts the rest to the current version, which the replacements are in already
            rest = reader.read(without(item, broken));
        } catch (Exception e) {
            return replacer.replace(item, reason(e)); // the box itself is broken as well
        }
        boolean complete = true;
        for (int i = 0; i < broken.size(); i++) {
            Child child = broken.get(i);
            CompoundBinaryTag fixed = rescue(child.item, reasons.get(i), reader, replacer);
            if (fixed == null) complete = false; // go on, every broken item is reported
            else rest = with(rest, new Child(child.component, child.at, fixed.remove(VERSION)));
        }
        if (!complete) return null;
        try {
            return reader.read(rest);
        } catch (Exception e) {
            return replacer.replace(item, reason(e));
        }
    }

    static String reason(Exception e) {
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    private static List<Child> children(CompoundBinaryTag item) {
        List<Child> out = new ArrayList<>();
        CompoundBinaryTag components = item.getCompound(COMPONENTS);
        for (BinaryTag entry : components.getList(CONTAINER)) {
            if (entry instanceof CompoundBinaryTag slot) {
                out.add(new Child(CONTAINER, slot.getInt("slot"), versioned(slot.getCompound("item"), item)));
            }
        }
        for (String component : ITEM_LISTS) {
            ListBinaryTag list = components.getList(component);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) instanceof CompoundBinaryTag inner) out.add(new Child(component, i, versioned(inner, item)));
            }
        }
        return out;
    }

    private static CompoundBinaryTag versioned(CompoundBinaryTag inner, CompoundBinaryTag outer) {
        BinaryTag version = outer.get(VERSION);
        return version == null ? inner : inner.put(VERSION, version);
    }

    private static CompoundBinaryTag without(CompoundBinaryTag item, List<Child> removed) {
        CompoundBinaryTag components = item.getCompound(COMPONENTS);
        for (String component : components.keySet()) {
            Set<Integer> gone = new HashSet<>();
            for (Child child : removed) if (child.component.equals(component)) gone.add(child.at);
            if (gone.isEmpty()) continue;
            ListBinaryTag list = components.getList(component);
            ListBinaryTag.Builder<CompoundBinaryTag> kept = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundBinaryTag entry = (CompoundBinaryTag) list.get(i);
                if (!gone.contains(component.equals(CONTAINER) ? entry.getInt("slot") : i)) kept.add(entry);
            }
            // Minecraft never writes an empty list, with one the rest would look as if something got lost
            ListBinaryTag left = kept.build();
            components = left.isEmpty() ? components.remove(component) : components.put(component, left);
        }
        return components.isEmpty() ? item.remove(COMPONENTS) : item.put(COMPONENTS, components);
    }

    /** Children have to come back in their original order. */
    private static CompoundBinaryTag with(CompoundBinaryTag item, Child child) {
        CompoundBinaryTag components = item.getCompound(COMPONENTS);
        List<BinaryTag> entries = new ArrayList<>(components.getList(child.component).stream().toList());
        if (child.component.equals(CONTAINER)) {
            entries.add(CompoundBinaryTag.builder().put("slot", IntBinaryTag.intBinaryTag(child.at)).put("item", child.item).build());
        } else {
            entries.add(Math.min(child.at, entries.size()), child.item);
        }
        ListBinaryTag.Builder<CompoundBinaryTag> list = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);
        for (BinaryTag entry : entries) list.add((CompoundBinaryTag) entry);
        return item.put(COMPONENTS, components.put(child.component, list.build()));
    }
}
