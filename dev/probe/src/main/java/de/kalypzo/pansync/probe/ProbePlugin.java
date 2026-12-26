package de.kalypzo.pansync.probe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.kalypzo.pantheon.Pantheon;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** Throwaway: measures handoff and item behaviour on the real servers. */
public final class ProbePlugin extends JavaPlugin {

    /** The prototype of stage 1, only running after "probe handoff". */
    private @Nullable HandoffProbe handoff;
    private SyncProbe sync;

    @Override
    public void onEnable() {
        sync = new SyncProbe(this);
        getServer().getPluginManager().registerEvents(sync, this);
    }

    @Override
    public void onDisable() {
        if (handoff != null) handoff.disable();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            switch (args[0]) {
                case "item" -> item(Path.of(args[1]));
                case "bulk" -> getServer().getScheduler().runTaskAsynchronously(this, () -> bulk(Path.of(args[1])));
                case "blob" -> handoff.blobSize(Integer.parseInt(args[1]));
                case "handoff" -> {
                    handoff = new HandoffProbe(this, Pantheon.get(this));
                    getServer().getPluginManager().registerEvents(handoff, this);
                }
                default -> sync.command(args);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        sender.sendMessage("done");
        return true;
    }

    private void item(Path file) throws IOException {
        JsonObject out = new JsonObject();
        out.addProperty("file", file.getFileName().toString());
        Outcome outcome = roundTrip(Files.readString(file));
        out.addProperty("result", outcome.error != null ? "error" : outcome.lost.isEmpty() ? "complete" : "changed");
        if (outcome.error != null) out.addProperty("error", outcome.error.toString());
        else out.addProperty("lost", String.join(", ", outcome.lost));
        getLogger().info("PROBE " + out);
    }

    private record Outcome(Throwable error, Set<String> lost, String after) {}

    private static Outcome roundTrip(String snbt) {
        CompoundBinaryTag before;
        byte[] bytes;
        try {
            bytes = ItemProbe.toItemBytes(snbt);
            before = ItemProbe.read(bytes);
        } catch (Exception e) {
            return new Outcome(new IllegalStateException("adventure-nbt", e), Set.of(), "");
        }
        try {
            CompoundBinaryTag after = ItemProbe.read(ItemStack.deserializeBytes(bytes).serializeAsBytes());
            return new Outcome(null, ItemProbe.lost(before, after),
                    net.kyori.adventure.nbt.TagStringIO.builder().emitHeterogeneousLists(true).build().asString(after));
        } catch (Exception e) {
            return new Outcome(e, Set.of(), "");
        }
    }

    /** Only sums: the file holds real player data. */
    private void bulk(Path file) {
        Map<String, Integer> sums = new TreeMap<>();
        getDataFolder().mkdirs();
        // The details stay on this machine, only the sums go to the log
        try (BufferedReader reader = Files.newBufferedReader(file);
                java.io.PrintWriter details = new java.io.PrintWriter(new java.io.File(getDataFolder(), "details.txt"))) {
            for (String line; (line = reader.readLine()) != null; ) {
                JsonObject json = JsonParser.parseString(line).getAsJsonObject();
                String version = json.get("v").getAsString();
                Outcome outcome = roundTrip(json.get("item").getAsString());
                sums.merge(version + " items", 1, Integer::sum);
                if (outcome.error != null || !outcome.lost.isEmpty()) {
                    details.println(version + "\t" + outcome.error + "\t" + outcome.lost + "\t" + json.get("item").getAsString()
                            + "\t" + outcome.after);
                }
                if (outcome.error != null) {
                    sums.merge(version + " error " + outcome.error.getClass().getSimpleName(), 1, Integer::sum);
                } else {
                    outcome.lost.stream().map(ProbePlugin::component).distinct()
                            .forEach(path -> sums.merge(version + " changed " + path, 1, Integer::sum));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        JsonObject out = new JsonObject();
        sums.forEach(out::addProperty);
        getLogger().info("PROBE " + out);
    }

    /** Where in the item, without indices and without names plugins or players chose. */
    private static String component(String path) {
        String plain = path.replaceAll("\\[\\d+]", "");
        int data = plain.indexOf("minecraft:custom_data");
        if (data >= 0) return plain.substring(0, data) + "minecraft:custom_data";
        int enchantments = plain.indexOf("enchantments.");
        return enchantments >= 0 ? plain.substring(0, enchantments) + "enchantments" : plain;
    }
}
