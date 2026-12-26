package de.kalypzo.pansync.paper;

import com.mojang.brigadier.tree.LiteralCommandNode;
import de.kalypzo.pansync.paper.husksync.HuskSyncImport;
import de.kalypzo.pansync.paper.husksync.ImportCommand;
import de.kalypzo.pansync.paper.husksync.ImportMessage;
import de.kalypzo.pansync.paper.husksync.PaperImportServer;
import de.kalypzo.pansync.paper.session.Lock;
import de.kalypzo.pansync.paper.session.SessionContext;
import de.kalypzo.pansync.paper.session.SessionMessage;
import de.kalypzo.pansync.paper.session.Sessions;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Recovery;
import de.kalypzo.pansync.paper.storage.SaveFiles;
import de.kalypzo.pansync.paper.storage.Storage;
import de.kalypzo.pansync.spi.PanSyncProvider;
import de.kalypzo.pantheon.Pantheon;
import de.kalypzo.pantheon.language.Language;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** Everything that needs Pantheon: puts panSync together, opens the gate, and takes it apart again. */
final class PanSyncRuntime {

    private static final long PAUSE_MILLIS = 1000;
    private static final long PENDING_TICKS = 40;

    private final JavaPlugin plugin;
    private final LoginGate gate;
    /** Ready before it is needed: nothing may go wrong between the stop and the last saves. */
    private @Nullable Component restart;
    private @Nullable Sessions sessions;
    private @Nullable Storage storage;

    PanSyncRuntime(JavaPlugin plugin, LoginGate gate) {
        this.plugin = plugin;
        this.gate = gate;
    }

    @SuppressWarnings({"deprecation", "unchecked"}) // there is no other way to the data version
    void start() {
        Pantheon pantheon = Pantheon.get(plugin);
        pantheon.config().language().register(PanSyncMessage.class, SessionMessage.class, ImportMessage.class);
        Language language = pantheon.language();
        restart = text(language, PanSyncMessage.RESTART);
        String node = nodeId(System.getenv(), Objects.requireNonNull(plugin.getServer().getPluginManager().getPlugin("Pantheon"))
                .getDataFolder().toPath().resolve("config.yml"));
        int version = Bukkit.getUnsafe().getDataVersion();
        SaveFiles files = new SaveFiles(plugin.getDataFolder().toPath(), plugin.getSLF4JLogger());
        Storage storage = new Storage(pantheon.players(), node, files, plugin.getSLF4JLogger(), Storage.every(PAUSE_MILLIS));
        this.storage = storage;
        Recovery recovery = new Recovery(storage, files, plugin.getSLF4JLogger());
        Sessions sessions = new Sessions(new SessionContext(plugin, storage, pantheon.mainThread(), version, language,
                plugin.getSLF4JLogger()));
        this.sessions = sessions;

        plugin.getServer().getPluginManager().registerEvents(sessions, plugin);
        Lock.register(plugin, sessions::locked);
        pantheon.players().onChange(Fields.TOKEN, (local, before, after) -> sessions.holderChanged(local.uniqueId(), after));
        pantheon.players().onChange(Fields.QUEUE, (local, before, after) -> sessions.giftsChanged(local.uniqueId()));
        plugin.getServer().getScheduler().runTaskTimer(plugin, sessions::tick, 20, 20);
        HuskSyncImport job = new HuskSyncImport(pantheon.players(), pantheon.store(Fields.MAIN, "state"), new PaperImportServer(),
                version, plugin.getDataFolder().toPath());
        ReleaseCommand release = new ReleaseCommand(pantheon.players(), storage, language);
        ImportCommand imports = new ImportCommand(job, plugin.getDataFolder().toPath().resolveSibling("HuskSync/config.yml"),
                language, plugin.getSLF4JLogger(), new AtomicBoolean());
        LiteralCommandNode<CommandSourceStack> command = Commands.literal("pansync")
                .requires(source -> source.getSender().hasPermission("pansync.admin"))
                .then(release.node()).then(imports.node()).build();
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(command, "Administration of panSync"));
        PanSyncProvider.register(user -> new PanSyncImpl(user, sessions, storage, version));

        gate.close(text(language, PanSyncMessage.STARTING));
        recovery.recover().thenRunAsync(() -> {
            plugin.getServer().getScheduler().runTaskTimer(plugin, new PendingSaves(recovery, sessions), PENDING_TICKS, PENDING_TICKS);
            gate.close(text(language, PanSyncMessage.NOT_IMPORTED));
            openOnceSettled(job, pantheon.mainThread(), 0);
        }, pantheon.mainThread());
    }

    /** In the default language: before the login nobody knows which one the player speaks. */
    private static Component text(Language language, PanSyncMessage message) {
        return language.message(message).component(language.defaultLocale());
    }

    /** Asks again and again, an event could get lost. Until there is a clear yes, everybody would start with old items. */
    private void openOnceSettled(HuskSyncImport job, Executor mainThread, int round) {
        if (!plugin.isEnabled()) return;
        if (plugin.getServer().getPluginManager().getPlugin("HuskSync") != null) {
            plugin.getSLF4JLogger().error("HuskSync is still installed. Both would write the same players, so nobody can join."
                    + " Remove its jar, keep its folder for the import, and restart.");
            return;
        }
        job.settled().whenCompleteAsync((settled, error) -> {
            if (error == null && settled) {
                gate.open();
                plugin.getSLF4JLogger().info("Ready, players may join");
                return;
            }
            if (round % 30 == 0) {
                plugin.getSLF4JLogger().warn(error != null ? "Nobody can join, the database does not answer: " + error
                        : "Nobody can join until the import from HuskSync is settled: /pansync import check, then"
                                + " /pansync import run. Or /pansync import skip, if there is nothing to import.");
            }
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> openOnceSettled(job, mainThread, round + 1), PENDING_TICKS);
        }, mainThread);
    }

    /**
     * As Pantheon resolves it, there is no API for it: its file only counts without any PANTHEON_ variable. A wrong name
     * would release the players of other servers.
     */
    static String nodeId(Map<String, String> env, Path config) {
        boolean fromEnv = env.entrySet().stream().anyMatch(e -> e.getKey().startsWith("PANTHEON_") && !e.getValue().isBlank());
        String node = fromEnv ? env.get("PANTHEON_NODE_ID")
                : YamlConfiguration.loadConfiguration(config.toFile()).getString("node-id");
        return node == null || node.isBlank() ? "local" : node.trim(); // only without Agora, otherwise Pantheon refuses to start
    }

    /** Also after a start that failed halfway. */
    void stop() {
        Component restart = this.restart;
        if (restart != null) gate.close(restart);
        PanSyncProvider.unregister();
        if (sessions != null) sessions.stop();
        if (storage != null) storage.close();
        if (restart == null || plugin.getServer().isStopping()) return;
        // Only panSync was disabled: nothing of what the players do now would be saved
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) player.kick(restart);
    }
}
