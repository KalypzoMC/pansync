package de.kalypzo.pansync.probe;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import de.kalypzo.pansync.PanSync;
import de.kalypzo.pansync.PanSyncItems;
import de.kalypzo.pansync.event.PanSyncDeliveredEvent;
import de.kalypzo.pansync.event.PanSyncItemUnreadableEvent;
import de.kalypzo.pansync.event.PanSyncLoadEvent;
import de.kalypzo.pansync.event.PanSyncReadyEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.TagStringIO;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** What the acceptance scenarios need to see and do on a server. Knows panSync only through its public API. */
final class SyncProbe implements Listener {

    private static final TagStringIO TEXT = TagStringIO.builder().emitHeterogeneousLists(true).build();
    private static final NamespacedKey PDC = new NamespacedKey("probe", "value");
    private static final NamespacedKey UPDATED = new NamespacedKey("probe", "updated");

    private final JavaPlugin plugin;
    private final PanSync sync;
    /** The numbers of the items PanSyncLoadEvent changes. A negative one makes the update of that item fail. */
    private List<Integer> update = List.of();
    private @Nullable Inventory trade;
    private @Nullable Inventory menu;
    /** Points a player gets after dying, 0: as usual. */
    private int deathExp;

    SyncProbe(JavaPlugin plugin) {
        this.plugin = plugin;
        this.sync = PanSync.get(plugin);
    }

    // ---------- commands ----------

    void command(String[] args) throws IOException {
        switch (args[0]) {
            case "dump" -> write("dump-" + args[1], dump(player(args[1])));
            // RCON drops commands of more than 1.4 kB, a full box needs twice that
            case "run" -> {
                String command = Files.readString(plugin.getDataPath().resolve("run.txt"));
                // A command inside a command would only run after its answer has been written
                Bukkit.getScheduler().runTask(plugin, () -> {
                    List<String> answer = new ArrayList<>();
                    Bukkit.dispatchCommand(Bukkit.createCommandSender(message -> answer.add(
                            PlainTextComponentSerializer.plainText().serialize(message))), command);
                    write("run", answer);
                });
            }
            case "loose" -> write("loose", loose());
            case "update" -> update = Arrays.stream(args).skip(1).map(Integer::valueOf).toList();
            case "pdc" -> player(args[1]).getPersistentDataContainer().set(PDC, PersistentDataType.STRING, args[2]);
            case "body" -> {
                Player player = player(args[1]);
                player.setHealth(Double.parseDouble(args[2]));
                player.setFoodLevel(Integer.parseInt(args[3]));
                player.setSaturation(Float.parseFloat(args[4]));
            }
            case "held" -> player(args[1]).getInventory().setHeldItemSlot(Integer.parseInt(args[2]));
            case "clearender" -> player(args[1]).getEnderChest().clear();
            case "ender" -> player(args[1]).openInventory(player(args[1]).getEnderChest());
            case "give" -> {
                // The item comes from the hand of the player named last, or is a numbered diamond
                ItemStack item = Bukkit.getItemFactory().createItemStack("minecraft:diamond[custom_data={pansync_test:" + args[3] + "}]");
                sync.give(UUID.fromString(args[1]), args[2], item).whenComplete((result, error) ->
                        log("give", "key", args[2], "result", error == null ? result.name() : error.toString()));
            }
            // What a click in the recipe book leaves behind while the player still has the old local inventory
            case "stale" -> {
                Player player = player(args[1]);
                player.getOpenInventory().getTopInventory().setItem(1, numbered("diamond", Integer.parseInt(args[2])));
                player.setItemOnCursor(numbered("diamond", Integer.parseInt(args[3])));
            }
            case "view" -> player(args[1]).openInventory(args[3].equals("ender_chest")
                    ? player(args[2]).getEnderChest() : player(args[2]).getInventory());
            case "window" -> window(player(args[1]), args[2], numbered("diamond", Integer.parseInt(args[3])));
            case "oversize" -> {
                Player player = player(args[1]);
                player.getInventory().setItem(0, numbered("diamond", 2701).asQuantity(150));
                ItemStack box = numbered("shulker_box", 2702);
                box.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(List.of(
                        numbered("emerald", 2703).asQuantity(120), numbered("oak_log", 2704))));
                player.getInventory().setItem(1, box);
            }
            case "deathexp" -> deathExp = Integer.parseInt(args[1]);
            case "load" -> sync.load(UUID.fromString(args[1])).whenComplete((state, error) -> log("load", "result",
                    error != null ? error.toString() : state.map(s -> s.unreadable().size() + " unreadable, "
                            + Arrays.stream(s.inventory()).filter(Objects::nonNull).count() + " in inventory, "
                            + Arrays.stream(s.enderChest()).filter(Objects::nonNull).count() + " in ender chest")
                            .orElse("empty")));
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    private static ItemStack numbered(String kind, int number) {
        return Bukkit.getItemFactory().createItemStack("minecraft:" + kind + "[custom_data={pansync_test:" + number + "}]");
    }

    /** A window as other plugins open it, with an item of the player in it. */
    private void window(Player player, String kind, ItemStack item) {
        switch (kind) {
            case "trade" -> {
                trade = Bukkit.createInventory(null, 9);
                player.openInventory(trade);
            }
            case "merchant" -> {
                Merchant merchant = Bukkit.createMerchant();
                MerchantRecipe recipe = new MerchantRecipe(ItemStack.of(Material.STONE), 9);
                recipe.addIngredient(ItemStack.of(Material.BEDROCK));
                merchant.setRecipes(List.of(recipe));
                MenuType.MERCHANT.builder().merchant(merchant).build(player).open();
            }
            case "anvil", "button" -> MenuType.ANVIL.create(player, Component.text("Probe")).open();
            case "crafting" -> MenuType.CRAFTING.create(player, Component.text("Probe")).open();
            default -> throw new IllegalArgumentException(kind);
        }
        var top = player.getOpenInventory().getTopInventory();
        if (kind.equals("button")) menu = top;
        top.setItem(kind.equals("crafting") ? 1 : 0, item);
        log("window", "kind", kind, "type", top.getType().name(), "location", String.valueOf(top.getLocation()));
    }

    /** As a trading plugin does it: what lies in the window goes back. */
    @EventHandler
    void closed(InventoryCloseEvent event) {
        if (event.getInventory().equals(menu)) menu.clear(); // its buttons are no items
        if (!event.getInventory().equals(trade)) return;
        for (ItemStack item : trade.getContents()) if (item != null) event.getPlayer().getInventory().addItem(item);
        trade.clear();
    }

    @EventHandler
    void died(PlayerDeathEvent event) {
        if (deathExp == 0) return;
        event.setKeepLevel(false);
        event.setNewExp(deathExp);
    }

    private static Player player(String name) {
        return Objects.requireNonNull(Bukkit.getPlayerExact(name), name);
    }

    private void write(String name, Object content) {
        try {
            Files.createDirectories(plugin.getDataPath());
            java.nio.file.Path part = Files.writeString(plugin.getDataPath().resolve(name + ".part"), new Gson().toJson(content));
            Files.move(part, plugin.getDataPath().resolve(name + ".json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // ---------- what is there ----------

    private JsonObject dump(Player player) throws IOException {
        JsonObject out = new JsonObject();
        out.addProperty("ready", sync.isReady(player));
        out.add("inventory", items(player.getInventory().getContents()));
        out.add("ender_chest", items(player.getEnderChest().getContents()));
        out.add("cursor", items(player.getItemOnCursor()));
        // Whatever window is open: its upper half, unless it is the ender chest itself
        var top = player.getOpenInventory().getTopInventory();
        out.add("open", items(top.equals(player.getEnderChest()) ? new ItemStack[0] : top.getContents()));
        out.addProperty("at", "%.2f %.2f".formatted(player.getLocation().getX(), player.getLocation().getZ()));
        JsonObject values = new JsonObject();
        values.addProperty("health", player.getHealth());
        values.addProperty("absorption", player.getAbsorptionAmount());
        values.addProperty("food", player.getFoodLevel());
        values.addProperty("saturation", player.getSaturation());
        values.addProperty("level", player.getLevel());
        values.addProperty("exp", player.getExp());
        values.addProperty("total_exp", player.getTotalExperience());
        values.addProperty("game_mode", player.getGameMode().name());
        values.addProperty("slot", player.getInventory().getHeldItemSlot());
        values.addProperty("pdc", player.getPersistentDataContainer().get(PDC, PersistentDataType.STRING));
        for (String name : List.of("max_health", "max_absorption", "luck", "scale", "step_height", "gravity")) {
            var instance = Objects.requireNonNull(player.getAttribute(Objects.requireNonNull(
                    org.bukkit.Registry.ATTRIBUTE.get(NamespacedKey.minecraft(name)))));
            values.addProperty(name, instance.getBaseValue() + " " + instance.getModifiers().stream()
                    .map(m -> m.getKey() + " " + m.getAmount() + " " + m.getOperation()).sorted().toList());
        }
        // Without durations, they run on; the scenario compares those roughly
        player.getActivePotionEffects().forEach(e -> {
            values.addProperty("effect " + e.getType().getKey().value(), e.getAmplifier() + " " + e.isAmbient() + " "
                    + e.hasParticles() + " " + e.hasIcon() + (e.getHiddenPotionEffect() == null ? "" : " hidden "
                    + e.getHiddenPotionEffect().getAmplifier()));
            values.addProperty("duration " + e.getType().getKey().value(), e.getDuration());
        });
        out.add("values", values);
        return out;
    }

    private static JsonObject items(ItemStack... items) throws IOException {
        JsonObject out = new JsonObject();
        for (int slot = 0; slot < items.length; slot++) {
            ItemStack item = items[slot];
            if (item == null || item.isEmpty()) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("nbt", text(ItemProbe.read(item.serializeAsBytes())));
            JsonArray custom = new JsonArray();
            customIds(item).forEach(custom::add);
            entry.add("craftengine", custom);
            out.add(Integer.toString(slot), entry);
        }
        return out;
    }

    /** What CraftEngine recognises, from the inside out. */
    private static List<String> customIds(ItemStack item) {
        List<String> out = new ArrayList<>();
        PanSyncItems.update(item, inner -> {
            // byItemStack only finds items that are defined here
            if (CraftEngineItems.byItemStack(inner) != null) out.add(String.valueOf(CraftEngineItems.getCustomItemId(inner)));
            return inner;
        });
        return out;
    }

    /** Items on the ground, and in the inventories of blocks nearby is nothing in these scenarios. */
    private static List<String> loose() throws IOException {
        List<String> out = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            for (Item item : world.getEntitiesByClass(Item.class)) {
                out.add(text(ItemProbe.read(item.getItemStack().serializeAsBytes())));
            }
        }
        return out;
    }

    /** The same text for the same item, whatever order the server keeps it in. */
    private static String text(BinaryTag tag) throws IOException {
        if (tag instanceof CompoundBinaryTag compound) {
            TreeMap<String, String> sorted = new TreeMap<>();
            for (String key : compound.keySet()) {
                BinaryTag value = Objects.requireNonNull(compound.get(key));
                if (!key.equals("DataVersion")) {
                    sorted.put(key, key.equals("hidden_components") ? sortedList((ListBinaryTag) value) : text(value));
                }
            }
            return sorted.entrySet().stream().map(e -> (e.getKey().contains(":") ? '"' + e.getKey() + '"' : e.getKey()) + ":" + e.getValue()).collect(Collectors.joining(",", "{", "}"));
        }
        if (tag instanceof ListBinaryTag list) {
            List<String> parts = new ArrayList<>();
            for (BinaryTag element : list) parts.add(text(element));
            return parts.toString();
        }
        return TEXT.asString(tag);
    }

    private static String sortedList(ListBinaryTag list) throws IOException {
        List<String> parts = new ArrayList<>();
        for (BinaryTag element : list) parts.add(text(element));
        return parts.stream().sorted().toList().toString();
    }

    // ---------- events ----------

    private void log(String event, String... more) {
        JsonObject out = new JsonObject();
        out.addProperty("event", event);
        for (int i = 0; i < more.length; i += 2) out.addProperty(more[i], more[i + 1]);
        plugin.getLogger().info("SYNC " + out);
    }

    @EventHandler
    void ready(PanSyncReadyEvent event) {
        log("ready", "player", event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void quit(PlayerQuitEvent event) {
        log("quit", "player", event.getPlayer().getName());
    }

    @EventHandler
    void delivered(PanSyncDeliveredEvent event) {
        log("delivered", "player", event.getPlayer().getName(), "key", event.key());
    }

    @EventHandler
    void unreadable(PanSyncItemUnreadableEvent event) {
        log("unreadable", "player", event.getPlayer().getName(), "container", event.container().name(),
                "slot", Integer.toString(event.slot()), "nbt", event.nbt(), "reason", event.reason());
    }

    @EventHandler
    void load(PanSyncLoadEvent event) {
        if (update.isEmpty()) return;
        event.updateItems(item -> {
            if (item.getPersistentDataContainer().has(UPDATED)) return item;
            try {
                CompoundBinaryTag data = ItemProbe.read(item.serializeAsBytes()).getCompound("components")
                        .getCompound("minecraft:custom_data");
                int number = data.getInt("pansync_test");
                if (update.contains(-number) && number != 0) throw new IllegalStateException("on purpose, item " + number);
                if (update.contains(number)) {
                    item.editPersistentDataContainer(pdc -> pdc.set(UPDATED, PersistentDataType.INTEGER, 1));
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return item;
        });
    }
}
