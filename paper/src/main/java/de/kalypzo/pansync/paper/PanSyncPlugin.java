package de.kalypzo.pansync.paper;

import de.kalypzo.pansync.spi.PanSyncProvider;
import de.kalypzo.pantheon.Pantheon;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** The plugin. Until everything is ready it lets nobody in: a player with an old inventory is worse than no player. */
public final class PanSyncPlugin extends JavaPlugin implements Listener {

    private static final long PAUSE_MILLIS = 1000;
    private static final long PENDING_TICKS = 40;

    /** Why nobody may join, {@code null} once everybody may. */
    private volatile @Nullable Component closed = Messages.NO_PANTHEON;
    private @Nullable Sessions sessions;
    private @Nullable Storage storage;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this); // first, so that nobody slips through a failed start
        // Only after a reload: what they changed without panSync belongs to nobody
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) player.kick(Messages.RESTART);
        if (getServer().getPluginManager().getPlugin("Pantheon") == null) {
            getLogger().severe("Pantheon is missing. Nobody can join.");
            return;
        }
        try {
            start(Pantheon.get(this));
        } catch (RuntimeException | LinkageError e) {
            getLogger().log(Level.SEVERE, "panSync could not start. Nobody can join.", e);
        }
    }

    @SuppressWarnings("deprecation") // there is no other way to the data version
    private void start(Pantheon pantheon) {
        String node = nodeId(System.getenv(), Objects.requireNonNull(getServer().getPluginManager().getPlugin("Pantheon"))
                .getDataFolder().toPath().resolve("config.yml"));
        int version = Bukkit.getUnsafe().getDataVersion();
        Storage storage = new Storage(pantheon.players(), node, getDataFolder().toPath(), getLogger(),
                Storage.every(PAUSE_MILLIS));
        this.storage = storage;
        Sessions sessions = new Sessions(new Session.Context(this, storage, pantheon.mainThread(), version, getLogger()));
        this.sessions = sessions;

        getServer().getPluginManager().registerEvents(sessions, this);
        Lock.register(this, sessions::locked);
        pantheon.players().onChange(Fields.TOKEN, (local, before, after) -> sessions.holderChanged(local.uniqueId(), after));
        pantheon.players().onChange(Fields.QUEUE, (local, before, after) -> sessions.giftsChanged(local.uniqueId()));
        getServer().getScheduler().runTaskTimer(this, sessions::tick, 20, 20);
        Objects.requireNonNull(getCommand("pansync")).setExecutor(new ReleaseCommand(pantheon.players(), storage));
        PanSyncProvider.register(plugin -> new PanSyncImpl(plugin, sessions, storage, version));

        closed = Messages.STARTING;
        storage.recover().thenRunAsync(() -> {
            closed = null;
            getLogger().info("Ready, players may join");
            getServer().getScheduler().runTaskTimer(this, new Pending(storage, sessions), PENDING_TICKS, PENDING_TICKS);
        }, pantheon.mainThread());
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

    /** Repeats the saves of players who are gone, one round after the other. */
    private static final class Pending implements Runnable {
        private final Storage storage;
        private final Sessions sessions;
        private java.util.concurrent.CompletableFuture<?> round = java.util.concurrent.CompletableFuture.completedFuture(null);

        Pending(Storage storage, Sessions sessions) {
            this.storage = storage;
            this.sessions = sessions;
        }

        @Override
        public void run() {
            if (round.isDone()) round = storage.sendPending(sessions.tokens()::contains);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void preLogin(AsyncPlayerPreLoginEvent event) {
        Component reason = closed;
        if (reason != null) event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }

    @Override
    public void onDisable() {
        closed = Messages.STARTING;
        PanSyncProvider.unregister();
        if (sessions != null) sessions.stop();
        if (storage != null) storage.close();
        if (getServer().isStopping()) return;
        // Only panSync was disabled: nothing of what the players do now would be saved
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) player.kick(Messages.RESTART);
    }
}
