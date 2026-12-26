package de.kalypzo.pansync.probe;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.NumberBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;

/** Turns item text into bytes Paper reads, and finds what is missing after a round trip. */
final class ItemProbe {

    private static final TagStringIO TEXT = TagStringIO.builder().acceptHeterogeneousLists(true).build();

    private ItemProbe() {}

    static byte[] toItemBytes(String snbt) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryTagIO.writer().write(wrap(TEXT.asCompound(snbt)), out, BinaryTagIO.Compression.GZIP);
        return out.toByteArray();
    }

    /** Minecraft stores a list of mixed types as compounds, the others under an empty key. */
    private static CompoundBinaryTag wrap(CompoundBinaryTag tag) {
        CompoundBinaryTag.Builder out = CompoundBinaryTag.builder();
        for (String key : tag.keySet()) out.put(key, wrap(tag.get(key)));
        return out.build();
    }

    private static BinaryTag wrap(BinaryTag tag) {
        if (tag instanceof CompoundBinaryTag compound) return wrap(compound);
        if (!(tag instanceof ListBinaryTag list)) return tag;
        ListBinaryTag.Builder<BinaryTag> out = ListBinaryTag.heterogeneousListBinaryTag();
        for (BinaryTag element : list) out.add(wrap(element));
        return out.build().wrapHeterogeneity();
    }

    static CompoundBinaryTag read(byte[] bytes) throws IOException {
        return BinaryTagIO.unlimitedReader().read(new ByteArrayInputStream(bytes), BinaryTagIO.Compression.GZIP);
    }

    /** Paths that are in {@code before} and missing or different in {@code after}. */
    static Set<String> lost(CompoundBinaryTag before, CompoundBinaryTag after) {
        Set<String> out = new TreeSet<>();
        for (String key : before.keySet()) {
            // Slot belongs to HuskSync's list, DataVersion to the bytes
            if (!key.equals("Slot") && !key.equals("DataVersion")) compare(key, before.get(key), after.get(key), out);
        }
        return out;
    }

    private static void compare(String path, BinaryTag before, BinaryTag after, Set<String> out) {
        if (path.endsWith(".count") && after == null && before instanceof NumberBinaryTag n && n.intValue() == 1) return;
        if (path.endsWith(".hidden_components") && before instanceof ListBinaryTag b && after instanceof ListBinaryTag a
                && Set.copyOf(b.stream().toList()).equals(Set.copyOf(a.stream().toList()))) return;
        if (before instanceof CompoundBinaryTag b && after instanceof CompoundBinaryTag a) {
            for (String key : b.keySet()) compare(path + "." + key, b.get(key), a.get(key), out);
        } else if (before instanceof ListBinaryTag b && after instanceof ListBinaryTag a && b.size() <= a.size()) {
            for (int i = 0; i < b.size(); i++) compare(path + "[" + i + "]", b.get(i), a.get(i), out);
        } else if (!before.equals(after)) {
            out.add(path);
        }
    }
}
