package de.kalypzo.pansync.paper.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import org.junit.jupiter.api.Test;

class ItemNbtTest {

    private static final String BAD = "{id:\"bad\",count:1}";
    private static final String GOOD = "{id:\"good\",count:1}";

    /** Like Paper: any item named bad, however deep, makes the whole item unreadable. */
    private static final ItemReader READER = item -> {
        if (ItemNbt.text(item).contains("\"bad")) throw new IllegalStateException("unknown thing");
        if (ItemNbt.text(item).contains(":[]")) throw new IllegalStateException("Minecraft leaves out empty lists");
        return item.putInt(ItemNbt.VERSION, 2);
    };

    private final List<String> asked = new ArrayList<>();

    private static CompoundBinaryTag tag(String snbt) throws Exception {
        return TagStringIO.tagStringIO().asCompound(snbt);
    }

    private static String box(String... items) {
        StringBuilder out = new StringBuilder("{id:\"box\",DataVersion:1,components:{\"minecraft:container\":[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) out.append(',');
            out.append("{slot:").append(i * 2).append(",item:").append(items[i]).append('}');
        }
        return out.append("]}}").toString();
    }

    private static String bundle(String... items) {
        return "{id:\"bundle\",components:{\"minecraft:bundle_contents\":[" + String.join(",", items) + "]}}";
    }

    private CompoundBinaryTag rescue(String snbt, String replacement) throws Exception {
        CompoundBinaryTag with = replacement == null ? null : tag(replacement);
        return ItemNbt.rescue(tag(snbt), "outer", READER, (item, reason) -> {
            asked.add(item.getString("id") + ": " + reason);
            return with;
        });
    }

    @Test
    void bytesComeBack() throws Exception {
        CompoundBinaryTag tag = tag(box(GOOD));
        assertThat(ItemNbt.parse(ItemNbt.bytes(tag))).isEqualTo(tag);
    }

    @Test
    void namesTheItemInTheBoxAndKeepsTheWholeBoxWithoutReplacement() throws Exception {
        assertThat(rescue(box(GOOD, BAD, GOOD), null)).isNull();
        assertThat(asked).containsExactly("bad: unknown thing");
    }

    @Test
    void replacementGoesIntoTheSameSlotAndTheRestStays() throws Exception {
        CompoundBinaryTag fixed = rescue(box(GOOD, BAD, GOOD), "{id:\"new\",DataVersion:2}");
        assertThat(ItemNbt.text(fixed)).contains("slot:0", "slot:2", "slot:4").contains("\"new\"").doesNotContain("bad");
        assertThat(fixed.getInt("DataVersion")).isEqualTo(2);
        assertThat(fixed.getCompound("components").getList("minecraft:container")).hasSize(3);
    }

    @Test
    void aBoxWithNothingButBrokenItemsStaysABox() throws Exception {
        CompoundBinaryTag fixed = rescue(box(BAD, BAD), GOOD);
        assertThat(asked).containsExactly("bad: unknown thing", "bad: unknown thing");
        assertThat(fixed.getString("id")).isEqualTo("box");
        assertThat(ItemNbt.text(fixed)).contains("good");
        asked.clear();
        assertThat(rescue(bundle(BAD), null)).isNull();
        assertThat(asked).containsExactly("bad: unknown thing");
    }

    @Test
    void findsAnItemInABundleInABox() throws Exception {
        CompoundBinaryTag fixed = rescue(box(bundle(GOOD, BAD, GOOD)), "{id:\"new\"}");
        assertThat(asked).containsExactly("bad: unknown thing");
        var inner = fixed.getCompound("components").getList("minecraft:container").getCompound(0).getCompound("item")
                .getCompound("components").getList("minecraft:bundle_contents");
        assertThat(inner.stream().map(t -> ((CompoundBinaryTag) t).getString("id"))).containsExactly("good", "new", "good");
    }

    @Test
    void severalBrokenItemsAreAllReported() throws Exception {
        assertThat(rescue(box(BAD, GOOD, BAD), null)).isNull();
        assertThat(asked).hasSize(2);
    }

    @Test
    void aBrokenBoxIsReportedItself() throws Exception {
        assertThat(rescue(box(GOOD).replace("\"box\"", "\"bad box\""), null)).isNull();
        assertThat(asked).containsExactly("bad box: outer");
    }

    @Test
    void sameIgnoresOrderButNotContent() throws Exception {
        assertThat(ItemNbt.same(tag("{a:1,b:[1,2]}"), tag("{b:[1,2],a:1}"))).isTrue();
        assertThat(ItemNbt.same(tag("{a:1,b:[1,2]}"), tag("{a:1}"))).isFalse();
        assertThat(ItemNbt.same(tag("{a:1}"), tag("{a:1,b:2}"))).isFalse();
        assertThat(ItemNbt.same(tag("{b:[1,2]}"), tag("{b:[2,1]}"))).isFalse();
        assertThat(ItemNbt.same(tag("{hidden_components:[\"x\",\"y\"]}"), tag("{hidden_components:[\"y\",\"x\"]}"))).isTrue();
    }
}
