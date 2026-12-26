package de.kalypzo.pansync.probe;

import static org.assertj.core.api.Assertions.assertThat;

import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import org.junit.jupiter.api.Test;

class ItemProbeTest {

    private static final String DISC = "{count:1,id:\"minecraft:music_disc_13\"%s}";
    private static final String SONG = ",components:{\"minecraft:jukebox_playable\":\"totorix:music.pudding\"}";

    private static CompoundBinaryTag tag(String snbt) throws Exception {
        return TagStringIO.tagStringIO().asCompound(snbt);
    }

    private static CompoundBinaryTag box(String disc) throws Exception {
        return tag("{count:1,id:\"minecraft:shulker_box\",components:{\"minecraft:container\":[{slot:3,item:" + disc + "}]}}");
    }

    @Test
    void readsHuskSyncText() throws Exception {
        CompoundBinaryTag tag = ItemProbe.read(ItemProbe.toItemBytes("{DataVersion:4671,Slot:4,components:"
                + "{\"minecraft:jukebox_playable\":\"totorix:music.pudding\"},count:1,id:\"minecraft:music_disc_13\"}"));
        assertThat(tag.getString("id")).isEqualTo("minecraft:music_disc_13");
        assertThat(tag.getInt("DataVersion")).isEqualTo(4671);
    }

    @Test
    void findsLostComponentInsideAContainer() throws Exception {
        assertThat(ItemProbe.lost(box(DISC.formatted(SONG)), box(DISC.formatted(""))))
                .containsExactly("components.minecraft:container[0].item.components");
        assertThat(ItemProbe.lost(box(DISC.formatted(SONG)), box(DISC.formatted(",components:{}"))))
                .containsExactly("components.minecraft:container[0].item.components.minecraft:jukebox_playable");
    }

    @Test
    void slotIsNotALoss() throws Exception {
        assertThat(ItemProbe.lost(tag("{Slot:4,count:1,id:\"a:b\"}"), tag("{count:1,id:\"a:b\"}"))).isEmpty();
    }

    @Test
    void readsMixedLists() throws Exception {
        assertThat(ItemProbe.read(ItemProbe.toItemBytes("{id:\"a:b\",lore:[{text:\"a\"},\"b\"]}")).getList("lore").size())
                .isEqualTo(2);
    }

    @Test
    void countOneIsTheDefault() throws Exception {
        assertThat(ItemProbe.lost(box("{count:1,id:\"a:b\"}"), box("{id:\"a:b\"}"))).isEmpty();
        assertThat(ItemProbe.lost(box("{count:2,id:\"a:b\"}"), box("{id:\"a:b\"}"))).hasSize(1);
    }

    @Test
    void hiddenComponentsAreASet() throws Exception {
        String item = "{components:{\"minecraft:tooltip_display\":{hidden_components:[%s]}}}";
        assertThat(ItemProbe.lost(tag(item.formatted("\"a\",\"b\"")), tag(item.formatted("\"b\",\"a\"")))).isEmpty();
        assertThat(ItemProbe.lost(tag(item.formatted("\"a\",\"b\"")), tag(item.formatted("\"b\",\"c\"")))).isNotEmpty();
    }

    @Test
    void changedValueIsALoss() throws Exception {
        assertThat(ItemProbe.lost(tag("{count:2}"), tag("{count:1}"))).containsExactly("count");
    }
}
