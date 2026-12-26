package de.kalypzo.pansync.paper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.key.Key;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.jspecify.annotations.Nullable;

/** Everything about a player except items, as text. Main thread. */
final class PlayerValues {

    private static final String HEALTH = "health";
    private static final String HUNGER = "hunger";
    private static final String XP = "xp";
    private static final String ATTRIBUTES = "attributes";
    private static final String EFFECTS = "effects";
    private static final String GAME_MODE = "game_mode";
    private static final String HOTBAR_SLOT = "hotbar_slot";
    private static final String PDC = "pdc";

    static final List<String> NAMES = List.of(HEALTH, HUNGER, XP, ATTRIBUTES, EFFECTS, GAME_MODE, HOTBAR_SLOT, PDC);

    /** Instead of numbers: who leaves dead arrives alive. */
    private static final String FULL = "full";

    /** Enchantments name their modifiers after the slot. */
    private static final Set<String> SLOTS = Set.of("mainhand", "offhand", "head", "chest", "legs", "feet", "body", "saddle");

    private PlayerValues() {}

    /** @param death how a dead player would respawn */
    static Map<String, String> capture(Player player, @Nullable PlayerDeathEvent death) {
        boolean dead = player.isDead();
        Map<String, String> out = new LinkedHashMap<>();
        out.put(HEALTH, dead ? FULL : player.getHealth() + ";" + player.getAbsorptionAmount());
        out.put(HUNGER, dead ? "20;5.0;0.0" : player.getFoodLevel() + ";" + player.getSaturation() + ";" + player.getExhaustion());
        out.put(XP, dead && death != null && !death.getKeepLevel()
                ? death.getNewLevel() + ";0.0;" + death.getNewTotalExp() + ";" + death.getNewExp()
                : player.getLevel() + ";" + player.getExp() + ";" + player.getTotalExperience());
        out.put(ATTRIBUTES, attributes(player).toString());
        out.put(EFFECTS, dead ? "[]" : effects(player).toString());
        out.put(GAME_MODE, player.getGameMode().name());
        out.put(HOTBAR_SLOT, Integer.toString(player.getInventory().getHeldItemSlot()));
        try {
            out.put(PDC, ItemCodec.encode(player.getPersistentDataContainer().serializeToBytes()));
        } catch (IOException e) {
            throw new UncheckedIOException(e); // memory only
        }
        return out;
    }

    /** Everything except the health, which may depend on what the player wears. A missing value stays as it is. */
    static void apply(Player player, Map<String, String> values) throws IOException {
        String mode = values.get(GAME_MODE);
        if (mode != null) player.setGameMode(GameMode.valueOf(mode));
        String attributes = values.get(ATTRIBUTES);
        if (attributes != null) applyAttributes(player, JsonParser.parseString(attributes).getAsJsonObject());
        String effects = values.get(EFFECTS);
        if (effects != null) {
            player.clearActivePotionEffects();
            for (JsonElement effect : JsonParser.parseString(effects).getAsJsonArray()) {
                applyEffect(player, effect.getAsJsonObject());
            }
        }
        String hunger = values.get(HUNGER);
        if (hunger != null) {
            String[] parts = hunger.split(";");
            player.setFoodLevel(Integer.parseInt(parts[0]));
            player.setSaturation(Float.parseFloat(parts[1]));
            player.setExhaustion(Float.parseFloat(parts[2]));
        }
        String xp = values.get(XP);
        if (xp != null) {
            String[] parts = xp.split(";");
            player.setLevel(Integer.parseInt(parts[0]));
            player.setExp(Float.parseFloat(parts[1]));
            player.setTotalExperience(Integer.parseInt(parts[2]));
            if (parts.length > 3) player.giveExp(Integer.parseInt(parts[3])); // as the respawn would have done
        }
        String slot = values.get(HOTBAR_SLOT);
        if (slot != null) player.getInventory().setHeldItemSlot(Integer.parseInt(slot));
        String pdc = values.get(PDC);
        if (pdc != null) player.getPersistentDataContainer().readFromBytes(ItemCodec.decode(pdc), true);
    }

    static void applyHealth(Player player, Map<String, String> values) {
        String health = values.get(HEALTH);
        if (health == null) return;
        AttributeInstance limit = player.getAttribute(Attribute.MAX_HEALTH);
        double max = limit == null ? 20 : limit.getValue();
        if (health.equals(FULL)) {
            player.setHealth(max);
            player.setAbsorptionAmount(0);
            return;
        }
        String[] parts = health.split(";");
        player.setHealth(Math.min(max, Double.parseDouble(parts[0])));
        AttributeInstance absorption = player.getAttribute(Attribute.MAX_ABSORPTION);
        double most = absorption == null ? 0 : absorption.getValue();
        player.setAbsorptionAmount(Math.min(most, Double.parseDouble(parts[1])));
    }

    // ---------- attributes ----------

    /** Not a constant: the registry behind them only exists on a server, the names above are needed in tests too. */
    private static List<Attribute> savedAttributes() {
        return List.of(Attribute.MAX_HEALTH, Attribute.MAX_ABSORPTION, Attribute.LUCK, Attribute.SCALE,
                Attribute.STEP_HEIGHT, Attribute.GRAVITY);
    }

    private static JsonObject attributes(Player player) {
        Set<Key> worn = wornModifiers(player);
        JsonObject out = new JsonObject();
        for (Attribute attribute : savedAttributes()) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) continue;
            JsonArray modifiers = new JsonArray();
            for (AttributeModifier modifier : instance.getModifiers()) {
                if (!own(modifier.getKey(), worn)) continue;
                JsonObject m = new JsonObject();
                m.addProperty("key", modifier.getKey().asString());
                m.addProperty("amount", modifier.getAmount());
                m.addProperty("operation", modifier.getOperation().name());
                modifiers.add(m);
            }
            JsonObject a = new JsonObject();
            a.addProperty("base", instance.getBaseValue());
            a.add("modifiers", modifiers);
            out.add(attribute.getKey().asString(), a);
        }
        return out;
    }

    private static void applyAttributes(Player player, JsonObject stored) {
        Set<Key> worn = wornModifiers(player);
        for (Attribute attribute : savedAttributes()) {
            AttributeInstance instance = player.getAttribute(attribute);
            JsonObject a = stored.getAsJsonObject(attribute.getKey().asString());
            if (instance == null || a == null) continue;
            instance.setBaseValue(a.get("base").getAsDouble());
            for (AttributeModifier old : List.copyOf(instance.getModifiers())) {
                if (own(old.getKey(), worn)) instance.removeModifier(old);
            }
            for (JsonElement element : a.getAsJsonArray("modifiers")) {
                JsonObject m = element.getAsJsonObject();
                NamespacedKey key = NamespacedKey.fromString(m.get("key").getAsString());
                if (key == null || instance.getModifier(key) != null) continue;
                instance.addModifier(new AttributeModifier(key, m.get("amount").getAsDouble(),
                        AttributeModifier.Operation.valueOf(m.get("operation").getAsString())));
            }
        }
    }

    /** Whether nobody but the player's data knows the modifier. Those of effects, items and creative mode come back. */
    static boolean own(NamespacedKey key, Set<Key> worn) {
        String value = key.value();
        if (worn.contains(key) || SLOTS.contains(value.substring(value.lastIndexOf('/') + 1)) && value.contains("/")) {
            return false;
        }
        return !key.namespace().equals(NamespacedKey.MINECRAFT)
                || !(value.startsWith("effect.") || value.startsWith("creative_mode_") || value.startsWith("armor."));
    }

    private static Set<Key> wornModifiers(Player player) {
        Set<Key> out = new HashSet<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.isEmpty()) continue;
            var modifiers = item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (modifiers != null) modifiers.modifiers().forEach(entry -> out.add(entry.modifier().getKey()));
        }
        return out;
    }

    // ---------- effects ----------

    private static JsonArray effects(Player player) {
        JsonArray out = new JsonArray();
        for (PotionEffect effect : player.getActivePotionEffects()) out.add(effect(effect));
        return out;
    }

    private static JsonObject effect(PotionEffect effect) {
        JsonObject out = new JsonObject();
        out.addProperty("type", effect.getType().getKey().asString());
        out.addProperty("duration", effect.getDuration());
        out.addProperty("amplifier", effect.getAmplifier());
        out.addProperty("ambient", effect.isAmbient());
        out.addProperty("particles", effect.hasParticles());
        out.addProperty("icon", effect.hasIcon());
        PotionEffect hidden = effect.getHiddenPotionEffect();
        if (hidden != null) out.add("hidden", effect(hidden));
        return out;
    }

    private static void applyEffect(Player player, JsonObject effect) {
        List<JsonObject> chain = new ArrayList<>();
        for (JsonObject e = effect; e != null; e = e.getAsJsonObject("hidden")) chain.addFirst(e);
        for (JsonObject e : chain) { // the weaker, longer one first: the game hides it again itself
            NamespacedKey key = NamespacedKey.fromString(e.get("type").getAsString());
            PotionEffectType type = key == null ? null : Registry.MOB_EFFECT.get(key);
            if (type == null) continue;
            player.addPotionEffect(new PotionEffect(type, e.get("duration").getAsInt(), e.get("amplifier").getAsInt(),
                    e.get("ambient").getAsBoolean(), e.get("particles").getAsBoolean(), e.get("icon").getAsBoolean()));
        }
    }
}
