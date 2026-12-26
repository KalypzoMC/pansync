package de.kalypzo.pansync.paper.husksync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.ItemNbt;
import de.kalypzo.pansync.paper.item.StoredItem;
import de.kalypzo.pansync.paper.session.PlayerValues;
import de.kalypzo.pansync.paper.storage.Fields;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.AttributeModifier;

/** Turns one state of HuskSync into panSync's form. For one use. */
final class HuskSyncReader {

    private static final String KEY = "husksync:";

    private final JsonObject data;
    private final ImportServer server;
    private final Map<String, String> values = new HashMap<>();
    private final List<String> notes = new ArrayList<>();
    private final List<String> lost = new ArrayList<>();
    /** Two items in one slot: the loader finds a free one. */
    private final List<StoredItem> unplaced = new ArrayList<>();
    private int items;
    private int unreadable;
    private int lockedMaps;

    HuskSyncReader(JsonObject data, ImportServer server) {
        this.data = data;
        this.server = server;
    }

    HuskSyncState read(boolean accept) throws Exception {
        for (String key : data.keySet()) {
            if (!key.startsWith(KEY)) notes.add("Daten eines anderen Plugins, nicht übernommen: " + key);
        }
        for (String name : List.of("inventory", "ender_chest")) {
            if (!data.has(KEY + name)) lost.add(name + " fehlt im Stand und wäre leer");
        }
        if (data.has(KEY + "inventory")) {
            CompoundBinaryTag inventory = ItemNbt.fromText(data.get(KEY + "inventory").getAsString());
            values.put(Fields.INVENTORY, items(PlayerContainer.INVENTORY, inventory.getCompound("items")));
            values.put("hotbar_slot", Integer.toString(Math.clamp(inventory.getInt("held_item_slot"), 0, 8)));
        }
        if (data.has(KEY + "ender_chest")) {
            values.put(Fields.ENDER_CHEST,
                    items(PlayerContainer.ENDER_CHEST, ItemNbt.fromText(data.get(KEY + "ender_chest").getAsString())));
        }
        values.put(Fields.UNREADABLE, ItemCodec.encode(unplaced));
        if (!lost.isEmpty()) {
            String text = "Es ginge etwas verloren: " + String.join("; ", lost);
            if (!accept) throw new UnusableStateException(text);
            notes.add(text + " (hingenommen)");
        }
        small();
        return new HuskSyncState(values, items, unreadable, lockedMaps, notes);
    }

    private String items(PlayerContainer container, CompoundBinaryTag stored) throws UnusableStateException {
        StringBuilder out = new StringBuilder();
        Set<Integer> used = new HashSet<>();
        int index = 0;
        for (BinaryTag entry : stored.getList("items")) {
            CompoundBinaryTag item = (CompoundBinaryTag) entry;
            int slot = item.getInt("Slot", index++);
            String id = item.getString("id");
            if (id.equals("minecraft:air")) continue;
            String where = container + " Slot " + slot + ": " + id;
            if (id.isEmpty()) {
                lost.add(where + "Item ohne id");
                continue;
            }
            if (!item.keySet().contains(ItemNbt.VERSION)) throw new UnusableStateException(where + " nennt keine Version");
            item = item.remove("Slot");
            items++;
            String text = ItemNbt.text(item);
            if (text.contains("husksync:persisted_locked_map") || text.contains("husksync:canvas_data")) lockedMaps++;
            try {
                CompoundBinaryTag lifted = server.lift(item);
                List<String> missing = ItemNbt.lost(item, lifted);
                if (!missing.isEmpty()) lost.add(where + " " + missing);
                item = lifted;
            } catch (Exception e) { // stays stored as it is, another server may know it
                unreadable++;
                notes.add("Hier unlesbar, bleibt gespeichert: " + where + ", " + ItemNbt.reason(e));
            }
            byte[] bytes = ItemNbt.bytes(item);
            if (slot < 0 || !used.add(slot)) {
                unplaced.add(new StoredItem(container, Math.max(0, slot), bytes));
                continue;
            }
            if (!out.isEmpty()) out.append(';');
            out.append(slot).append(':').append(ItemCodec.encode(bytes));
        }
        return out.toString();
    }

    private JsonObject object(String name) {
        return data.has(KEY + name) ? JsonParser.parseString(data.get(KEY + name).getAsString()).getAsJsonObject() : null;
    }

    private void small() throws Exception {
        JsonObject health = object("health");
        if (health != null) {
            double hp = health.get("health").getAsDouble();
            values.put("health", hp > 0 ? hp + ";0.0" : PlayerValues.FULL); // saved while dead
        }
        JsonObject hunger = object("hunger");
        if (hunger != null) {
            values.put("hunger", hunger.get("food_level").getAsInt() + ";" + hunger.get("saturation").getAsFloat() + ";"
                    + hunger.get("exhaustion").getAsFloat());
        }
        JsonObject xp = object("experience");
        if (xp != null) {
            values.put("xp", Math.max(0, xp.get("exp_level").getAsInt()) + ";"
                    + Math.clamp(xp.get("exp_progress").getAsFloat(), 0f, 1f) + ";"
                    + Math.max(0, xp.get("total_experience").getAsInt()));
        }
        JsonObject mode = object("game_mode");
        if (mode != null) {
            String name = GameMode.valueOf(mode.get("game_mode").getAsString()).name();
            values.put("game_mode", name);
            if (!name.equals("SURVIVAL")) notes.add("Spielmodus " + name);
        }
        JsonObject attributes = object("attributes");
        if (attributes != null) values.put("attributes", attributes(attributes.getAsJsonArray("attributes"), notes).toString());
        if (data.has(KEY + "potion_effects")) {
            values.put("effects", effects(JsonParser.parseString(data.get(KEY + "potion_effects").getAsString())
                    .getAsJsonArray()).toString());
        }
        if (data.has(KEY + "persistent_data")) {
            byte[] pdc = ItemNbt.plainBytes(ItemNbt.fromText(data.get(KEY + "persistent_data").getAsString()));
            server.checkPdc(pdc);
            values.put("pdc", ItemCodec.encode(pdc));
        }
    }

    private static JsonObject attributes(JsonArray stored, List<String> notes) {
        JsonObject out = new JsonObject();
        for (JsonElement element : stored) {
            JsonObject attribute = element.getAsJsonObject();
            JsonArray modifiers = new JsonArray();
            for (JsonElement m : attribute.getAsJsonArray("modifiers")) {
                JsonObject modifier = m.getAsJsonObject();
                NamespacedKey key = NamespacedKey.fromString(modifier.get("name").getAsString());
                if (key == null) notes.add("Attribut-Modifikator ohne gültigen Namen, nicht übernommen: " + modifier);
                if (key == null || !PlayerValues.own(key, Set.of())) continue; // the game sets it again
                JsonObject copy = new JsonObject();
                copy.addProperty("key", key.asString());
                copy.add("amount", modifier.get("amount"));
                copy.addProperty("operation", AttributeModifier.Operation.values()[modifier.get("operation").getAsInt()].name());
                modifiers.add(copy);
            }
            JsonObject copy = new JsonObject();
            copy.add("base", attribute.get("baseValue"));
            copy.add("modifiers", modifiers);
            out.add(attribute.get("name").getAsString(), copy);
        }
        return out;
    }

    private static JsonArray effects(JsonArray stored) {
        JsonArray out = new JsonArray();
        for (JsonElement element : stored) {
            JsonObject effect = element.getAsJsonObject();
            JsonObject copy = new JsonObject();
            for (String same : List.of("type", "duration", "amplifier")) copy.add(same, effect.get(same));
            copy.add("ambient", effect.get("is_ambient"));
            copy.add("particles", effect.get("show_particles"));
            copy.add("icon", effect.get("has_icon"));
            out.add(copy);
        }
        return out;
    }
}
