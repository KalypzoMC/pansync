package de.kalypzo.pansync.probe;

import static de.kalypzo.pantheon.data.Condition.eq;
import static de.kalypzo.pantheon.data.Condition.exists;
import static de.kalypzo.pantheon.data.Condition.not;

import com.google.gson.JsonObject;
import de.kalypzo.pantheon.Pantheon;
import de.kalypzo.pantheon.data.DataNamespace;
import de.kalypzo.pantheon.data.Field;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Hands a blob over between servers the way the design does, and logs when what happened. */
final class HandoffProbe implements Listener {

    private static final DataNamespace OWNER = DataNamespace.of("pansync_probe");
    private static final DataNamespace DATA = DataNamespace.of("pansync_probe_data");
    /** null instead of a default: "nobody" is a missing field. */
    private static final Field<String> HOLDER = OWNER.ofString("holder", null);
    private static final Field<String> BLOB = DATA.ofString("blob", "");
    private static final Field<Long> SEQ = DATA.ofLong("seq", 0L);

    private static final int RETRY_TICKS = 20;
    private static final int GIVE_UP_TICKS = 200;

    private final JavaPlugin plugin;
    private final Pantheon pantheon;
    private final String node = System.getenv("PANTHEON_NODE_ID");
    private final Map<UUID, Claim> claims = new ConcurrentHashMap<>();
    private String blob = random(4000);

    private static final class Claim {
        final String token = UUID.randomUUID().toString();
        volatile boolean claimed;
        volatile boolean over;
        boolean asking;
        int ticks;
    }

    HandoffProbe(JavaPlugin plugin, Pantheon pantheon) {
        this.plugin = plugin;
        this.pantheon = pantheon;
        pantheon.players().onChange(HOLDER, (local, before, after) -> {
            Claim claim = claims.get(local.uniqueId());
            Player player = Bukkit.getPlayer(local.uniqueId());
            if (after == null && claim != null && player != null) claim(player, claim);
        });
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    void blobSize(int bytes) {
        blob = random(bytes);
    }

    private static String random(int length) {
        Random random = new Random(1);
        StringBuilder out = new StringBuilder(length);
        for (int i = 0; i < length; i++) out.append((char) ('A' + random.nextInt(26)));
        return out.toString();
    }

    private void log(UUID player, String event, String... more) {
        long now = System.currentTimeMillis();
        JsonObject out = new JsonObject();
        out.addProperty("node", node);
        out.addProperty("player", player.toString());
        out.addProperty("event", event);
        out.addProperty("t", now);
        for (int i = 0; i < more.length; i += 2) out.addProperty(more[i], more[i + 1]);
        plugin.getLogger().info("HANDOFF " + out);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void preLoginStart(AsyncPlayerPreLoginEvent event) {
        log(event.getUniqueId(), "prelogin_start");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void preLoginEnd(AsyncPlayerPreLoginEvent event) {
        log(event.getUniqueId(), "prelogin_end");
    }

    @EventHandler
    void configure(AsyncPlayerConnectionConfigureEvent event) {
        log(event.getConnection().getProfile().getId(), "configure");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void join(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        log(player.getUniqueId(), "join");
        Claim claim = new Claim();
        claims.put(player.getUniqueId(), claim);
        claim(player, claim);
    }

    private void claim(Player player, Claim claim) {
        if (claim.claimed || claim.over || claim.asking) return;
        claim.asking = true;
        UUID uuid = player.getUniqueId();
        pantheon.players().data(uuid).atomic().require(HOLDER, not(exists())).set(HOLDER, claim.token).commit()
                .whenCompleteAsync((ok, error) -> {
                    claim.asking = false;
                    if (error != null) log(uuid, "claim_error", "error", error.toString());
                    if (error != null || !ok || claim.over) return;
                    claim.claimed = true;
                    long live = pantheon.getPlayer(player).data().get(SEQ);
                    log(uuid, "claimed", "seq", Long.toString(live));
                    pantheon.players().load(uuid).thenAccept(doc -> log(uuid, "fresh", "live", Long.toString(live),
                            "stored", Long.toString(doc.map(d -> d.get(SEQ)).orElse(0L))));
                }, pantheon.mainThread());
    }

    private void tick() {
        claims.forEach((uuid, claim) -> {
            if (claim.claimed || claim.over) return;
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && ++claim.ticks % RETRY_TICKS == 0) claim(player, claim);
            if (claim.ticks >= GIVE_UP_TICKS) abort(uuid, claim);
        });
    }

    private void abort(UUID uuid, Claim claim) {
        claim.over = true;
        log(uuid, "aborted");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    void quit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        log(uuid, "quit", "cursor", event.getPlayer().getItemOnCursor().getType().name());
        Claim claim = claims.remove(uuid);
        if (claim == null) return;
        if (!claim.claimed && !claim.over) abort(uuid, claim);
        // Also after an abort: a claim still on its way must not keep the player forever
        save(uuid, claim);
    }

    private void save(UUID uuid, Claim claim) {
        pantheon.players().data(uuid).atomic().require(HOLDER, eq(claim.token)).set(BLOB, blob).inc(SEQ, 1)
                .unset(HOLDER).commit().whenComplete((ok, error) ->
                        log(uuid, error == null && ok ? "saved" : "save_failed", "error", String.valueOf(error)));
    }

    void disable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            log(player.getUniqueId(), "disable", "cursor", player.getItemOnCursor().getType().name());
            Claim claim = claims.remove(player.getUniqueId());
            if (claim != null) save(player.getUniqueId(), claim);
        }
    }
}
