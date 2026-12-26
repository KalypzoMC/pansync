package de.kalypzo.pansync.paper.item;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.IntBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.StringBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import org.jspecify.annotations.Nullable;

/** Paper's item bytes as NBT: finds out whether something got lost, and which item in a box cannot be read. */
public final class ItemNbt {

    public static final String VERSION = "DataVersion";
    private static final List<String> POT_SIDES = List.of("back", "left", "right", "front");
    private static final String COMPONENTS = "components";
    private static final String CONTAINER = "minecraft:container";
    /** Components that are plain lists of items. */
    private static final List<String> ITEM_LISTS = List.of("minecraft:bundle_contents", "minecraft:charged_projectiles");
    private static final TagStringIO TEXT =
            TagStringIO.builder().acceptHeterogeneousLists(true).emitHeterogeneousLists(true).build();

    private ItemNbt() {}

    public static CompoundBinaryTag parse(byte[] bytes) throws IOException {
        return BinaryTagIO.unlimitedReader().read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP);
    }

    public static byte[] bytes(CompoundBinaryTag tag) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            BinaryTagIO.writer().write(tag, out, BinaryTagIO.Compression.GZIP);
        } catch (IOException e) {
            throw new IllegalStateException(e); // memory only
        }
        return out.toByteArray();
    }

    /** Without compression, as Paper stores a PDC. */
    public static byte[] plainBytes(CompoundBinaryTag tag) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(tag, out, BinaryTagIO.Compression.NONE);
        return out.toByteArray();
    }

    public static CompoundBinaryTag plain(byte[] bytes) throws IOException {
        return BinaryTagIO.unlimitedReader().read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.NONE);
    }

    public static CompoundBinaryTag fromText(String text) throws IOException {
        return (CompoundBinaryTag) wrap(TEXT.asCompound(resolved(text)));
    }

    /** Adventure only drops the backslash: a line break, which Minecraft writes as \\n, would become the letter n. */
    private static String resolved(String text) throws IOException {
        StringBuilder out = new StringBuilder(text.length());
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote == 0) {
                if (c == '"' || c == '\'') quote = c;
            } else if (c == quote) {
                quote = 0;
            } else if (c == '\\' && i + 1 < text.length()) {
                c = text.charAt(++i);
                switch (c) {
                    case 'b' -> c = '\b';
                    case 't' -> c = '\t';
                    case 'n' -> c = '\n';
                    case 'f' -> c = '\f';
                    case 'r' -> c = '\r';
                    case 'x' -> {
                        c = (char) Integer.parseInt(text.substring(i + 1, i + 3), 16);
                        i += 2;
                    }
                    case '\\', '"', '\'' -> {}
                    default -> throw new IOException("Unknown escape \\" + c); // Minecraft writes no others
                }
                if (c == '\\' || c == '"' || c == '\'') out.append('\\');
            }
            out.append(c);
        }
        return out.toString();
    }

    /** Minecraft stores a list of mixed types as compounds, the others under an empty key. */
    private static BinaryTag wrap(BinaryTag tag) {
        if (tag instanceof CompoundBinaryTag compound) {
            CompoundBinaryTag.Builder out = CompoundBinaryTag.builder();
            for (String key : compound.keySet()) out.put(key, wrap(compound.get(key)));
            return out.build();
        }
        if (!(tag instanceof ListBinaryTag list)) return tag;
        ListBinaryTag.Builder<BinaryTag> out = ListBinaryTag.heterogeneousListBinaryTag();
        for (BinaryTag element : list) out.add(wrap(element));
        return out.build().wrapHeterogeneity();
    }

    public static String text(CompoundBinaryTag tag) {
        try {
            return TEXT.asString(tag);
        } catch (IOException e) {
            throw new IllegalStateException(e); // memory only
        }
    }

    /** Whether both say the same about an item, no matter in which order. */
    public static boolean same(@Nullable BinaryTag a, @Nullable BinaryTag b) {
        if (a instanceof CompoundBinaryTag x && b instanceof CompoundBinaryTag y) {
            x = withoutSingleCount(x);
            y = withoutSingleCount(y);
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

    /** Minecraft leaves the count of a single item out inside a box, HuskSync's library does not. */
    private static CompoundBinaryTag withoutSingleCount(CompoundBinaryTag tag) {
        return tag.keySet().contains("id") && tag.getInt("count") == 1 ? tag.remove("count") : tag;
    }

    /**
     * What of an item is gone or different after it was lifted to this version, as paths. Only what Minecraft is known to
     * rebuild between 1.21.11 and 26.3 is no loss.
     */
    public static List<String> lost(CompoundBinaryTag before, CompoundBinaryTag after) {
        List<String> out = new ArrayList<>();
        lost("", before.remove(VERSION), after.remove(VERSION), out);
        return out;
    }

    private static void lost(String path, BinaryTag before, @Nullable BinaryTag after, List<String> out) {
        if (before instanceof CompoundBinaryTag b) {
            b = withoutSingleCount(b);
            String id = b.getString("id");
            if (after instanceof CompoundBinaryTag a && id.equals("minecraft:filled_map")
                    && a.getString("id").matches("minecraft:\\w+_map") && !a.getString("id").equals(id)) {
                // A treasure map got its own type, which brings the name and the colour with it
                b = b.putString("id", a.getString("id"));
                b = b.put(COMPONENTS, b.getCompound(COMPONENTS).remove("minecraft:item_name").remove("minecraft:map_color"));
            }
            if (id.equals("minecraft:goat_horn")
                    && b.getCompound(COMPONENTS).getString("minecraft:instrument").equals("minecraft:ponder_goat_horn")) {
                b = b.put(COMPONENTS, b.getCompound(COMPONENTS).remove("minecraft:instrument")); // the default now
            }
            if (b.isEmpty() && after == null && path.endsWith("." + COMPONENTS)) return; // others are markers, like unbreakable
            if (after instanceof CompoundBinaryTag a) {
                for (String key : b.keySet()) lost(path + "." + key, Objects.requireNonNull(b.get(key)), a.get(key), out);
                return;
            }
        }
        if (before instanceof ListBinaryTag b && path.endsWith(".minecraft:pot_decorations")
                && after instanceof CompoundBinaryTag a && b.size() <= POT_SIDES.size()) {
            for (int i = 0; i < b.size(); i++) {
                String side = POT_SIDES.get(i);
                if (!b.getString(i).equals(a.getCompound(side).getString("id"))) out.add(path + "." + side);
            }
            return;
        }
        if (before instanceof ListBinaryTag b && after instanceof ListBinaryTag a && a.size() == b.size()
                && !path.endsWith(".hidden_components")) {
            for (int i = 0; i < b.size(); i++) lost(path + "[" + i + "]", b.get(i), a.get(i), out);
            return;
        }
        if (path.endsWith(".hidden_components") && elements(before).equals(elements(after))) return;
        if (before instanceof StringBinaryTag b && after instanceof StringBinaryTag a && path.endsWith(".translate")
                && b.value().startsWith("filled_map.")
                && a.value().equals("item.minecraft." + b.value().substring("filled_map.".length()) + "_map")) return;
        if (!before.equals(after)) out.add(path);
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
    public static @Nullable CompoundBinaryTag rescue(CompoundBinaryTag item, String reason, ItemReader reader, ItemReplacer replacer) {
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

    public static String reason(Exception e) {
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
