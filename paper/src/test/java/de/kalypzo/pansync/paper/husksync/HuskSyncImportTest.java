package de.kalypzo.pansync.paper.husksync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.ItemNbt;
import de.kalypzo.pansync.paper.item.StoredItem;
import de.kalypzo.pansync.paper.storage.FakePlayers;
import de.kalypzo.pansync.paper.storage.Fields;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HuskSyncImportTest {

    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID SNAPSHOT = UUID.randomUUID();

    @TempDir
    Path folder;
    private final FakePlayers database = new FakePlayers();
    private final List<HuskSyncRow> rows = new ArrayList<>();
    private HuskSyncImport job;

    /** Knows everything but "bad", and forgets "secret" of an item. */
    private static final ImportServer SERVER = new ImportServer() {
        @Override
        public CompoundBinaryTag lift(CompoundBinaryTag item) {
            if (item.getString("id").equals("bad")) throw new IllegalStateException("unknown item");
            return item.remove("secret").putInt("DataVersion", 9);
        }

        @Override
        public void checkPdc(byte[] pdc) {}
    };

    @BeforeEach
    void job() {
        job = new HuskSyncImport(database.service, database.store, SERVER, 9, folder);
    }

    // ---------- a state as HuskSync writes it ----------

    private static byte[] state(String items, String... more) {
        JsonObject data = new JsonObject();
        data.addProperty("husksync:inventory", "{held_item_slot:3,items:{items:[" + items + "],size:41}}");
        data.addProperty("husksync:ender_chest", "{size:27}");
        for (int i = 0; i < more.length; i += 2) data.addProperty("husksync:" + more[i], more[i + 1]);
        JsonObject root = new JsonObject();
        root.addProperty("format_version", 5);
        root.addProperty("platform_type", "bukkit");
        root.add("data", data);
        return snappy(root.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Only literals, that is valid too. */
    private static byte[] snappy(byte[] text) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int rest = text.length;
        for (; rest >= 0x80; rest >>= 7) out.write(rest | 0x80);
        out.write(rest);
        for (int at = 0; at < text.length; at += 60) {
            int size = Math.min(60, text.length - at);
            out.write(size - 1 << 2);
            out.write(text, at, size);
        }
        return out.toByteArray();
    }

    private static String item(int slot, String id) {
        return "{Slot:" + slot + ",DataVersion:4,count:1,id:\"" + id + "\"}";
    }

    private static HuskSyncState read(byte[] state) throws Exception {
        return HuskSyncState.read(state, SERVER, false);
    }

    private static CompoundBinaryTag tag(String text) throws Exception {
        return ItemNbt.fromText(text);
    }

    // ---------- reading ----------

    @Test
    void unpacksCopiesThatOverlapAndRefusesDamagedData() {
        assertThat(Snappy.decompress(new byte[] {8, 1 << 2, 'a', 'b', (6 - 1) << 2 | 2, 2, 0})).isEqualTo("abababab".getBytes());
        byte[] long300 = "x".repeat(300).getBytes();
        byte[] packed = new byte[305];
        System.arraycopy(new byte[] {(byte) 0xAC, 2, (byte) (61 << 2), 43, 1}, 0, packed, 0, 5);
        System.arraycopy(long300, 0, packed, 5, 300);
        assertThat(Snappy.decompress(packed)).isEqualTo(long300);
        assertThatThrownBy(() -> Snappy.decompress(new byte[] {9, 1 << 2, 'a', 'b'})).hasMessageContaining("statt");
        assertThatThrownBy(() -> Snappy.decompress(new byte[] {-1, -1, -1, -1, 7, 0, 'a'})).hasMessageContaining("Länge");
    }

    @Test
    void everyItemKeepsItsSlotAndIsInTheNewForm() throws Exception {
        HuskSyncState state = read(state(item(40, "shield") + "," + item(0, "sword") + "," + item(5, "minecraft:air")));
        List<StoredItem> items = ItemCodec.slots(PlayerContainer.INVENTORY, state.values().get(Fields.INVENTORY));
        assertThat(items).extracting(StoredItem::slot).containsExactly(40, 0);
        assertThat(ItemNbt.parse(items.get(1).data())).isEqualTo(tag("{DataVersion:9,count:1,id:\"sword\"}"));
        assertThat(state.values()).containsEntry("hotbar_slot", "3").containsEntry(Fields.ENDER_CHEST, "")
                .containsEntry(Fields.UNREADABLE, "").doesNotContainKeys("attributes", "health");
        assertThat(state.items()).isEqualTo(2);
    }

    @Test
    void anUnreadableItemKeepsItsOriginalBytes() throws Exception {
        HuskSyncState state = read(state(item(7, "bad")));
        byte[] stored = ItemCodec.slots(PlayerContainer.INVENTORY, state.values().get(Fields.INVENTORY)).getFirst().data();
        assertThat(ItemNbt.parse(stored)).isEqualTo(tag("{DataVersion:4,count:1,id:\"bad\"}"));
        assertThat(state.unreadable()).isEqualTo(1);
        assertThat(state.notes()).singleElement().asString().contains("Slot 7", "bad", "unknown item");
    }

    @Test
    void twoItemsInOneSlotAreBothKept() throws Exception {
        HuskSyncState state = read(state(item(7, "a") + "," + item(7, "b")));
        assertThat(ItemCodec.slots(PlayerContainer.INVENTORY, state.values().get(Fields.INVENTORY))).hasSize(1);
        assertThat(ItemCodec.list(state.values().get(Fields.UNREADABLE))).singleElement()
                .satisfies(s -> assertThat(ItemNbt.parse(s.data()).getString("id")).isEqualTo("b"));
    }

    @Test
    void smallValuesAreTranslated() throws Exception {
        var values = read(state("", "health", "{\"health\":13.5,\"health_scale\":20.0,\"is_health_scaled\":false}",
                "hunger", "{\"food_level\":17,\"saturation\":2.5,\"exhaustion\":0.5}",
                "experience", "{\"total_experience\":160,\"exp_level\":10,\"exp_progress\":0.25}",
                "game_mode", "{\"game_mode\":\"CREATIVE\"}",
                "potion_effects", "[{\"type\":\"minecraft:speed\",\"amplifier\":1,\"duration\":600,\"is_ambient\":false,"
                        + "\"show_particles\":true,\"has_icon\":true}]",
                "attributes", "{\"attributes\":[{\"name\":\"minecraft:max_health\",\"baseValue\":24.0,\"modifiers\":["
                        + "{\"name\":\"p:luck\",\"amount\":2.0,\"operation\":1,\"slotGroup\":\"any\"},"
                        + "{\"name\":\"minecraft:effect.speed\",\"amount\":2.0,\"operation\":0,\"slotGroup\":\"any\"}]}]}",
                "persistent_data", "{\"p:n\":5}")).values();
        assertThat(values).containsEntry("health", "13.5;0.0").containsEntry("hunger", "17;2.5;0.5")
                .containsEntry("xp", "10;0.25;160").containsEntry("game_mode", "CREATIVE");
        assertThat(JsonParser.parseString(values.get("effects"))).isEqualTo(JsonParser.parseString("[{\"type\":\"minecraft:speed\","
                + "\"duration\":600,\"amplifier\":1,\"ambient\":false,\"particles\":true,\"icon\":true}]"));
        assertThat(JsonParser.parseString(values.get("attributes"))).isEqualTo(JsonParser.parseString("{\"minecraft:max_health\":"
                + "{\"base\":24.0,\"modifiers\":[{\"key\":\"p:luck\",\"amount\":2.0,\"operation\":\"ADD_SCALAR\"}]}}"));
        assertThat(ItemNbt.plain(ItemCodec.decode(values.get("pdc")))).isEqualTo(tag("{\"p:n\":5}"));
    }

    @Test
    void whoWasSavedDeadArrivesAlive() throws Exception {
        assertThat(read(state("", "health", "{\"health\":0.0}")).values()).containsEntry("health", "full");
    }

    @Test
    void onlyWhatMinecraftRebuildsIsNoLoss() throws Exception {
        String map = "{id:\"minecraft:filled_map\",count:1,components:{\"minecraft:map_id\":7,\"minecraft:map_color\":3,"
                + "\"minecraft:item_name\":{translate:\"filled_map.buried_treasure\"}}}";
        assertThat(ItemNbt.lost(tag("{id:\"box\",components:{\"minecraft:container\":[{slot:1,item:" + map + "}]}}"),
                tag("{id:\"box\",components:{\"minecraft:container\":[{slot:1,item:{id:\"minecraft:buried_treasure_map\","
                        + "components:{\"minecraft:map_id\":7}}}]}}"))).isEmpty();
        assertThat(ItemNbt.lost(tag(map), tag("{id:\"minecraft:buried_treasure_map\"}"))).as("the map itself is gone")
                .containsExactly(".components");
        assertThat(ItemNbt.lost(tag("{id:\"pot\",components:{\"minecraft:pot_decorations\":[\"a\",\"b\",\"b\",\"b\"]}}"),
                tag("{id:\"pot\",components:{\"minecraft:pot_decorations\":{back:{id:\"b\"},left:{id:\"b\"},right:{id:\"b\"},"
                        + "front:{id:\"b\"}}}}"))).hasSize(1);
        String horn = "{id:\"minecraft:goat_horn\",components:{\"minecraft:instrument\":\"minecraft:%s_goat_horn\"}}";
        assertThat(ItemNbt.lost(tag(horn.formatted("ponder")), tag("{id:\"minecraft:goat_horn\"}"))).isEmpty();
        assertThat(ItemNbt.lost(tag(horn.formatted("sing")), tag("{id:\"minecraft:goat_horn\"}"))).hasSize(1);
        assertThat(ItemNbt.lost(tag("{id:\"a\",count:2}"), tag("{id:\"a\"}"))).containsExactly(".count");
        assertThat(ItemNbt.same(tag("{id:\"a\",count:1}"), tag("{id:\"a\"}"))).isTrue();
        assertThat(ItemNbt.same(tag("{id:\"a\",count:2}"), tag("{id:\"a\"}"))).isFalse();
    }

    @Test
    void controlCharactersInTextsSurvive() throws Exception {
        assertThat(tag("{a:\"1\\n2\\t3\\\\n\\x1b\\\"\",'b\\n':'\\x27\"\\'n'}"))
                .isEqualTo(CompoundBinaryTag.builder().putString("a", "1\n2\t3\\n\u001b\"").putString("b\n", "'\"'n").build());
        assertThatThrownBy(() -> tag("{a:\"\\q\"}")).as("rather fail than guess").hasMessageContaining("\\q");
    }

    @Test
    void aLostMarkerIsALoss() throws Exception {
        assertThat(ItemNbt.lost(tag("{id:\"a\",components:{\"minecraft:unbreakable\":{}}}"), tag("{id:\"a\"}")))
                .containsExactly(".components");
        assertThat(ItemNbt.lost(tag("{id:\"a\",components:{\"minecraft:glider\":{},b:1}}"), tag("{id:\"a\",components:{b:1}}")))
                .containsExactly(".components.minecraft:glider");
        assertThat(ItemNbt.lost(tag("{id:\"a\",components:{}}"), tag("{id:\"a\"}"))).isEmpty();
    }

    @Test
    void whatIsLeftOutIsReported() throws Exception {
        assertThatThrownBy(() -> read(state("{Slot:2,DataVersion:4,count:1}"))).hasMessageContaining("Slot 2", "ohne id");
        byte[] noChest = snappy(("{\"format_version\":5,\"platform_type\":\"bukkit\",\"data\":{\"other:coins\":\"5\","
                + "\"husksync:inventory\":\"{held_item_slot:0,items:{size:41}}\"}}").getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> read(noChest)).hasMessageContaining("ender_chest fehlt");
        assertThat(HuskSyncState.read(noChest, SERVER, true).notes()).anyMatch(n -> n.contains("other:coins"));
    }

    // ---------- the whole import ----------

    private List<String> run(boolean write) throws Exception {
        return job.run(each -> {
            rows.forEach(each);
            return 2;
        }, write);
    }

    private void player(UUID id, byte[] state) {
        rows.add(new HuskSyncRow(id, "somebody", SNAPSHOT, state));
    }

    @Test
    void theCheckWritesNothing() throws Exception {
        player(PLAYER, state(item(0, "sword")));
        assertThat(run(false)).contains("Lesbar: 1 Spieler mit 1 Items", "Ohne Stand in HuskSync, gelten als neu: 2");
        assertThat(database.docs).isEmpty();
        assertThat(job.settled().join()).isFalse();
    }

    @Test
    void theRunStoresAndOpensAndASecondOneChangesNothing() throws Exception {
        player(PLAYER, state(item(0, "sword")));
        run(true);
        assertThat(database.of(PLAYER)).containsEntry(Fields.DATA_VERSION, 9).doesNotContainKey(Fields.HOLDER);
        assertThat(job.settled().join()).isTrue();
        Object before = List.copyOf(database.of(PLAYER).entrySet());
        rows.clear();
        player(PLAYER, state(item(0, "other")));
        assertThat(run(true)).contains("Hatten schon einen Stand in panSync, unverändert: 1");
        assertThat(List.copyOf(database.of(PLAYER).entrySet())).isEqualTo(before);
    }

    @Test
    void whoOnlyPlayedOnHuskSyncSinceGetsTheNewerState() throws Exception {
        player(PLAYER, state(item(0, "sword"), "game_mode", "{\"game_mode\":\"SURVIVAL\"}"));
        run(true);
        rows.clear();
        byte[] newer = state(item(0, "other"));
        rows.add(new HuskSyncRow(PLAYER, "somebody", UUID.randomUUID(), newer));
        assertThat(run(true)).contains("Importiert: 1 Spieler mit 1 Items");
        assertThat(database.of(PLAYER)).containsEntry(Fields.VALUES.get(Fields.INVENTORY), read(newer).values().get(Fields.INVENTORY))
                .doesNotContainKey(Fields.VALUES.get("game_mode"));

        database.of(PLAYER).put(Fields.SAVE_NO, 1L); // has played on panSync, now nobody can tell which one is newer
        rows.clear();
        rows.add(new HuskSyncRow(PLAYER, "somebody", UUID.randomUUID(), state(item(0, "third"))));
        assertThat(run(true)).contains("Hatten schon einen Stand in panSync, unverändert: 1", "Importiert: 0 Spieler mit 0 Items");
        assertThat(Files.readString(folder.resolve("import-run.txt"))).contains("UNVERÄNDERT somebody (" + PLAYER);
    }

    @Test
    void aNewerBrokenStateDoesNotLeaveTheOldOne() throws Exception {
        player(PLAYER, state(item(0, "sword")));
        run(true);
        rows.clear();
        rows.add(new HuskSyncRow(PLAYER, "somebody", UUID.randomUUID(), new byte[] {1, 2, 3}));
        run(true);
        assertThat(database.of(PLAYER)).containsKey(Fields.IMPORT_ERROR).doesNotContainKey(Fields.DATA_VERSION);
    }

    @Test
    void anEmptyDatabaseOrOnlyFailuresKeepTheNetworkClosed() throws Exception {
        assertThat(run(true)).anyMatch(l -> l.contains("NICHT erledigt"));
        player(PLAYER, new byte[] {1, 2, 3});
        assertThat(run(true)).anyMatch(l -> l.contains("NICHT erledigt"));
        assertThat(job.settled().join()).isFalse();
    }

    @Test
    void aBrokenStateKeepsOnlyItsPlayerOut() throws Exception {
        UUID other = UUID.randomUUID();
        player(PLAYER, new byte[] {1, 2, 3});
        player(other, state(item(0, "sword")));
        assertThat(run(true)).contains("Fehlgeschlagen: 1, diese Spieler kommen nicht herein");
        assertThat(database.of(PLAYER)).containsOnlyKeys(Fields.IMPORT_ERROR);
        assertThat(database.of(other)).containsKey(Fields.DATA_VERSION);
        assertThat(Files.readString(folder.resolve("import-run.txt"))).contains("FEHLGESCHLAGEN somebody (" + PLAYER);
        assertThat(job.skip(PLAYER).join()).isTrue();
        assertThat(database.of(PLAYER)).as("empty, not what a server has kept from long ago")
                .containsEntry(Fields.DATA_VERSION, 9).containsEntry(Fields.VALUES.get(Fields.INVENTORY), "")
                .containsEntry(Fields.VALUES.get(Fields.ENDER_CHEST), "").containsEntry(Fields.VALUES.get("xp"), "0;0.0;0")
                .doesNotContainKey(Fields.IMPORT_ERROR);
        assertThat(job.skip(PLAYER).join()).isFalse();
    }

    @Test
    void aBrokenStateDoesNotLockOutWhoPlaysAlready() throws Exception {
        database.of(PLAYER).put(Fields.DATA_VERSION, 9);
        player(PLAYER, new byte[] {1, 2, 3});
        run(true);
        assertThat(database.of(PLAYER)).doesNotContainKey(Fields.IMPORT_ERROR);
    }

    @Test
    void aLossNeedsTheConsentOfAnAdmin() throws Exception {
        player(PLAYER, state("{Slot:0,DataVersion:4,id:\"sword\",secret:1}"));
        run(true);
        assertThat(database.of(PLAYER).get(Fields.IMPORT_ERROR)).asString().contains("Slot 0", ".secret");
        job.accept(PLAYER);
        run(true);
        assertThat(database.of(PLAYER)).containsKey(Fields.DATA_VERSION).doesNotContainKey(Fields.IMPORT_ERROR);
    }

    @Test
    void aLostAnswerIsNoProblemAndNoAnswerAtAllKeepsTheNetworkClosed() throws Exception {
        player(PLAYER, state(item(0, "sword")));
        database.trouble.add(FakePlayers.Trouble.ANSWER_LOST);
        assertThat(run(true)).contains("Importiert: 1 Spieler mit 1 Items");
        database.docs.clear();
        database.stored.clear();
        for (int i = 0; i < 3; i++) database.trouble.add(FakePlayers.Trouble.OFFLINE);
        assertThatThrownBy(() -> run(true)).hasRootCauseMessage("offline").hasMessageContaining(PLAYER.toString());
        assertThat(job.settled().join()).isFalse();
    }

    @Test
    void aPlayerOnAServerIsNotTouchedAndTheNetworkStaysClosed() throws Exception {
        database.of(PLAYER).put(Fields.HOLDER, "farmwelt");
        player(PLAYER, state(item(0, "sword")));
        assertThat(run(true)).contains("Gerade auf einem Server, nicht importiert: 1");
        assertThat(database.of(PLAYER)).containsOnlyKeys(Fields.HOLDER);
        assertThat(job.settled().join()).isFalse();
    }

    // ---------- HuskSync's config ----------

    @Test
    void findsTheDatabaseInTheConfigAndNeverShowsThePassword() throws Exception {
        Path config = Files.writeString(folder.resolve("config.yml"), """
                database:
                  type: POSTGRES
                  credentials:
                    host: db
                    port: 5432
                    database: husk
                    username: me
                    password: geheim
                    parameters: ?useSSL=false
                  table_names:
                    users: other_users
                """);
        HuskSyncDatabase found = HuskSyncDatabase.from(config);
        assertThat(found).isEqualTo(new HuskSyncDatabase("jdbc:postgresql://db:5432/husk?useSSL=false", "me", "geheim",
                "other_users", "husksync_user_data"));
        assertThat(found.toString()).isEqualTo("jdbc:postgresql://db:5432/husk");
        Files.writeString(config, "database:\n  type: MYSQL\n");
        assertThatThrownBy(() -> HuskSyncDatabase.from(config)).hasMessageContaining("MYSQL");
    }
}
