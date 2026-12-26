package de.kalypzo.pansync.paper.session;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.jspecify.annotations.Nullable;

/** All players on this server. Main thread only. */
public final class Sessions implements Listener {

    /** Docker and hosters kill a server that stops for too long; what is not confirmed by then lies in a file. */
    private static final long STOP_SECONDS = 15;

    private final Map<UUID, Session> sessions = new HashMap<>();
    private final SessionContext context;

    public Sessions(SessionContext context) {
        this.context = context;
    }

    public @Nullable Session get(Player player) {
        Session session = sessions.get(player.getUniqueId());
        return session != null && session.player == player ? session : null;
    }

    /** Players without a session are no real ones, for example NPCs of a plugin. */
    public boolean locked(Player player) {
        Session session = get(player);
        return session != null && !session.ready();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void join(PlayerJoinEvent event) {
        Session session = new Session(event.getPlayer(), context);
        sessions.put(event.getPlayer().getUniqueId(), session);
        session.claim();
    }

    /** The holder of a player on this server changed in the database. */
    public void holderChanged(UUID player, @Nullable String token) {
        Session session = sessions.get(player);
        if (session == null) return;
        if (token == null) session.claim();
        if (!session.token.equals(token)) session.verify();
    }

    public void giftsChanged(UUID player) {
        Session session = sessions.get(player);
        if (session != null) session.lookForGifts();
    }

    /** The tokens of all players here. */
    public Set<String> tokens() {
        return sessions.values().stream().map(session -> session.token).collect(Collectors.toSet());
    }

    public void tick() {
        for (Session session : List.copyOf(sessions.values())) {
            try {
                session.tick();
            } catch (RuntimeException | LinkageError e) {
                context.log().error("Could not save {}", session.player.getName(), e); // the others still are
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void death(PlayerDeathEvent event) {
        Session session = get(event.getEntity());
        if (session != null) session.died(event);
    }

    /** Comes before the quit event, and right after it the server drops what the menu held. */
    @EventHandler(priority = EventPriority.HIGHEST)
    void close(InventoryCloseEvent event) {
        if (event.getReason() != InventoryCloseEvent.Reason.DISCONNECT) return;
        Session session = event.getPlayer() instanceof Player player ? get(player) : null;
        if (session != null) session.collectLeftovers();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    void quit(PlayerQuitEvent event) {
        Session session = get(event.getPlayer());
        if (session == null) return;
        sessions.remove(event.getPlayer().getUniqueId());
        try {
            session.quit();
        } catch (RuntimeException | Error e) {
            context.log().error("{} could not be saved and cannot play anywhere until this server restarts or an admin uses"
                    + " /pansync release. What happened since the last save is lost.", event.getPlayer().getName(), e);
        }
    }

    /**
     * The server stops, and the first plugin goes. While all of them still listen they can give back what lies in their
     * windows; later the server closes those without anybody noticing.
     */
    @EventHandler
    void pluginDisabled(PluginDisableEvent event) {
        if (!context.plugin().getServer().isStopping() && event.getPlugin() != context.plugin()) return;
        for (Session session : List.copyOf(sessions.values())) session.closeWindow();
    }

    /** All files first, then the database, and waits for it: afterwards nothing runs here any more. */
    public void stop() {
        List<Supplier<CompletableFuture<?>>> send = new ArrayList<>();
        for (Session session : List.copyOf(sessions.values())) {
            try {
                send.add(session.stop());
            } catch (RuntimeException | LinkageError e) {
                context.log().error("Could not save {}", session.player.getName(), e);
            }
        }
        sessions.clear();
        CompletableFuture<?>[] sent = send.stream().map(Supplier::get).toArray(CompletableFuture[]::new);
        try {
            CompletableFuture.allOf(sent).get(STOP_SECONDS, TimeUnit.SECONDS);
            context.log().info("Saved and released {} players", sent.length);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | java.util.concurrent.ExecutionException e) {
            context.log().warn("Not every save was confirmed, the next start catches up: {}", e.toString());
        }
    }
}
