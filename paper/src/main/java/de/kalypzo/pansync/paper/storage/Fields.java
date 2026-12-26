package de.kalypzo.pansync.paper.storage;

import de.kalypzo.pantheon.data.DataNamespace;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything panSync stores. Only ever written with conditions: Pantheon would keep an unconditional write for hours and
 * replay it over a newer state.
 */
public final class Fields {

    public static final DataNamespace MAIN = DataNamespace.of("pansync");
    /** Apart from the rest, so that a change of XP does not send the inventory to every listener. */
    private static final DataNamespace ITEMS = DataNamespace.of("pansync_items");
    private static final DataNamespace GIVE = DataNamespace.of("pansync_give");

    /** The server the player belongs to, missing if none. */
    public static final Field<String> HOLDER = MAIN.ofString("holder", null);
    /** Random for each claim. Every write is bound to it. */
    public static final Field<String> TOKEN = MAIN.ofString("holder_token", null);
    public static final Field<Long> SAVE_NO = MAIN.ofLong("save_no", 0);
    /** Ids of the last saves, to recognise a save whose answer got lost. */
    public static final Field<List<String>> RECENT = MAIN.ofList("recent_saves", String.class);
    /** Of the newest Minecraft version that saved the player; 0 means nothing is stored yet. */
    public static final Field<Integer> DATA_VERSION = MAIN.ofInt("data_version", 0);

    /** Why the state from HuskSync could not be taken over. The player stays out until an admin has solved it. */
    public static final Field<String> IMPORT_ERROR = MAIN.ofString("import_error", null);
    /** In the store, not at a player: how the import was settled for the whole network. */
    public static final Field<String> IMPORT = MAIN.ofString("import", null);

    /** Waiting gifts: key, space, item in Base64. */
    public static final Field<List<String>> QUEUE = GIVE.ofList("queue", String.class);
    /** shortcut: grows with every gift for good, about 40 bytes each; expire keys if someone gives thousands per player. */
    public static final Field<Set<String>> GIVEN = GIVE.ofSet("given", String.class);

    public static final String HEALTH = "health";
    public static final String HUNGER = "hunger";
    public static final String XP = "xp";
    public static final String ATTRIBUTES = "attributes";
    public static final String EFFECTS = "effects";
    public static final String GAME_MODE = "game_mode";
    public static final String HOTBAR_SLOT = "hotbar_slot";
    public static final String PDC = "pdc";
    public static final String INVENTORY = "inventory";
    public static final String ENDER_CHEST = "ender_chest";
    public static final String UNREADABLE = "unreadable";

    /** The state itself: text, so that a save looks the same in the database and in a file. */
    public static final Map<String, Field<String>> VALUES;

    static {
        Map<String, Field<String>> values = new LinkedHashMap<>();
        for (String name : List.of(HEALTH, HUNGER, XP, ATTRIBUTES, EFFECTS, GAME_MODE, HOTBAR_SLOT, PDC)) {
            values.put(name, MAIN.ofString(name, null));
        }
        for (String name : List.of(INVENTORY, ENDER_CHEST, UNREADABLE)) values.put(name, ITEMS.ofString(name, null));
        VALUES = Collections.unmodifiableMap(values);
    }

    private Fields() {}

    public static Map<String, String> values(Doc doc) {
        Map<String, String> out = new HashMap<>();
        VALUES.forEach((name, field) -> doc.find(field).ifPresent(value -> out.put(name, value)));
        return out;
    }
}
