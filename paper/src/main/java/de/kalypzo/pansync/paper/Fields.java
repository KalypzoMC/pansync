package de.kalypzo.pansync.paper;

import de.kalypzo.pantheon.data.DataNamespace;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.Field;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything panSync stores. Only ever written with conditions: Pantheon would keep an unconditional write for hours and
 * replay it over a newer state.
 */
final class Fields {

    private static final DataNamespace MAIN = DataNamespace.of("pansync");
    /** Apart from the rest, so that a change of XP does not send the inventory to every listener. */
    private static final DataNamespace ITEMS = DataNamespace.of("pansync_items");
    private static final DataNamespace GIVE = DataNamespace.of("pansync_give");

    /** The server the player belongs to, missing if none. */
    static final Field<String> HOLDER = MAIN.ofString("holder", null);
    /** Random for each claim. Every write is bound to it. */
    static final Field<String> TOKEN = MAIN.ofString("holder_token", null);
    static final Field<Long> SAVE_NO = MAIN.ofLong("save_no", 0);
    /** Ids of the last saves, to recognise a save whose answer got lost. */
    static final Field<List<String>> RECENT = MAIN.ofList("recent_saves", String.class);
    /** Of the newest Minecraft version that saved the player; 0 means nothing is stored yet. */
    static final Field<Integer> DATA_VERSION = MAIN.ofInt("data_version", 0);

    /** Waiting gifts: key, space, item in Base64. */
    static final Field<List<String>> QUEUE = GIVE.ofList("queue", String.class);
    /** shortcut: grows with every gift for good, about 40 bytes each; expire keys if someone gives thousands per player. */
    static final Field<Set<String>> GIVEN = GIVE.ofSet("given", String.class);

    static final String INVENTORY = "inventory";
    static final String ENDER_CHEST = "ender_chest";
    static final String UNREADABLE = "unreadable";

    /** The state itself: text, so that a save looks the same in the database and in a file. */
    static final Map<String, Field<String>> VALUES = new LinkedHashMap<>();

    static {
        for (String name : PlayerValues.NAMES) VALUES.put(name, MAIN.ofString(name, null));
        for (String name : List.of(INVENTORY, ENDER_CHEST, UNREADABLE)) VALUES.put(name, ITEMS.ofString(name, null));
    }

    private Fields() {}

    static Map<String, String> values(Doc doc) {
        Map<String, String> out = new HashMap<>();
        VALUES.forEach((name, field) -> doc.find(field).ifPresent(value -> out.put(name, value)));
        return out;
    }
}
