package de.kalypzo.pansync.paper.session;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.storage.Fields;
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
public final class PlayerValues {

    /** Instead of numbers: who leaves dead arrives alive. */
    public static final String FULL = "full";

    /** Enchantments name their modifiers after the slot. */
    private static final Set<String> SLOTS = Set.of("mainhand", "offhand", "head", "chest", "legs", "feet", "body", "saddle");

    private final Player player;

    PlayerValues(Player player) {
        this.player = player;
    }

    /** @param death how a dead player would respawn */
    Map<String, String> capture(@Nullable PlayerDeathEvent death) {
        boolean dead = player.isDead();
        Map<String, String> out = new LinkedHashMap<>();
        out.put(Fields.HEALTH, dead ? FULL : player.getHealth() + ";" + player.getAbsorptionAmount());
        out.put(Fields.HUNGER, dead ? "20;5.0;0.0" : player.getFoodLevel() + ";" + player.getSaturation() + ";" + player.getExhaustion());
        out.put(Fields.XP, dead && death != null && !death.getKeepLevel()
                ? death.getNewLevel() + ";0.0;" + death.getNewTotalExp() + ";" + death.getNewExp()
                : player.getLevel() + ";" + player.getExp() + ";" + player.getTotalExperience());
        out.put(Fields.ATTRIBUTES, attributes().toString());
        out.put(Fields.EFFECTS, dead ? "[]" : effects().toString());
        out.put(Fields.GAME_MODE, player.getGameMode().name());
        out.put(Fields.HOTBAR_SLOT, Integer.toString(player.getInventory().getHeldItemSlot()));
        try {
            out.put(Fields.PDC, ItemCodec.encode(player.getPersistentDataContainer().serializeToBytes()));
        } catch (IOException e) {
            throw new UncheckedIOException(e); // memory only
        }
        return out;
    }

    /** Everything except the health, which may depend on what the player wears. A missing value stays as it is. */
    void apply(Map<String, String> values) throws IOException {
        String mode = values.get(Fields.GAME_MODE);
        if (mode != null) player.setGameMode(GameMode.valueOf(mode));
        String attributes = values.get(Fields.ATTRIBUTES);
        if (attributes != null) applyAttributes(JsonParser.parseString(attributes).getAsJsonObject());
        String effects = values.get(Fields.EFFECTS);
        if (effects != null) {
            player.clearActivePotionEffects();
            for (JsonElement effect : JsonParser.parseString(effects).getAsJsonArray()) {
                applyEffect(effect.getAsJsonObject());
            }
        }
        String hunger = values.get(Fields.HUNGER);
        if (hunger != null) {
            String[] parts = hunger.split(";");
            player.setFoodLevel(Integer.parseInt(parts[0]));
            player.setSaturation(Float.parseFloat(parts[1]));
            player.setExhaustion(Float.parseFloat(parts[2]));
        }
        String xp = values.get(Fields.XP);
        if (xp != null) {
            String[] parts = xp.split(";");
            player.setLevel(Integer.parseInt(parts[0]));
            player.setExp(Float.parseFloat(parts[1]));
            player.setTotalExperience(Integer.parseInt(parts[2]));
            if (parts.length > 3) player.giveExp(Integer.parseInt(parts[3])); // as the respawn would have done
        }
        String slot = values.get(Fields.HOTBAR_SLOT);
        if (slot != null) player.getInventory().setHeldItemSlot(Integer.parseInt(slot));
        String pdc = values.get(Fields.PDC);
        if (pdc != null) player.getPersistentDataContainer().readFromBytes(ItemCodec.decode(pdc), true);
    }

    void applyHealth(Map<String, String> values) {
        String health = values.get(Fields.HEALTH);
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

    private JsonObject attributes() {
        Set<Key> worn = wornModifiers();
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

    private void applyAttributes(JsonObject stored) {
        Set<Key> worn = wornModifiers();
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
    public static boolean own(NamespacedKey key, Set<Key> worn) {
        String value = key.value();
        if (worn.contains(key) || SLOTS.contains(value.substring(value.lastIndexOf('/') + 1)) && value.contains("/")) {
            return false;
        }
        return !key.namespace().equals(NamespacedKey.MINECRAFT)
                || !(value.startsWith("effect.") || value.startsWith("creative_mode_") || value.startsWith("armor."));
    }

    private Set<Key> wornModifiers() {
        Set<Key> out = new HashSet<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.isEmpty()) continue;
            var modifiers = item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (modifiers != null) modifiers.modifiers().forEach(entry -> out.add(entry.modifier().getKey()));
        }
        return out;
    }

    // ---------- effects ----------

    private JsonArray effects() {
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

    private void applyEffect(JsonObject effect) {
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
