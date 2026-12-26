package de.kalypzo.pansync.paper.session;

import de.kalypzo.pansync.event.PanSyncReadyEvent;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Storage;
import de.kalypzo.pantheon.data.Doc;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** One player on this server from join to quit. Main thread only. */
public final class Session {

    private enum State {
        /** Waits until the server before has let go. */
        WAITING,
        /** The state is in the player, one tick is missing. */
        APPLIED,
        READY,
        /** Leaves without being saved: the player does not or no longer belong to this server. */
        REJECTED,
        CLOSED
    }

    private static final long GIVE_UP_NANOS = 10_000_000_000L;
    private static final int UNSURE_CLAIM_ROUNDS = 30;

    final Player player;
    final String token = UUID.randomUUID().toString();

    private final SessionContext context;
    private final UUID uuid;
    private final Leftovers leftovers;
    private final PlayerItems items;
    private final PlayerValues playerValues;
    private final SessionGifts gifts;
    private final SessionSaves saves;
    private final List<Consumer<Player>> whenReady = new ArrayList<>();
    private final @Nullable ItemStack[] atJoin;
    private final long joined = System.nanoTime();

    private State state = State.WAITING;
    private Component rejection = Component.empty();
    private CompletableFuture<?> attempt = CompletableFuture.completedFuture(null);
    private boolean unsureClaim;

    Session(Player player, SessionContext context) {
        this.player = player;
        this.uuid = player.getUniqueId();
        this.context = context;
        this.leftovers = new Leftovers(player);
        this.items = new PlayerItems(player, leftovers, context.version(), context.log());
        this.playerValues = new PlayerValues(player);
        this.gifts = new SessionGifts(player, token, context, this::ready, this::saveSoon);
        this.saves = new SessionSaves(player, token, context, items, playerValues, gifts, this::takenAway);
        this.atJoin = PlayerItems.copy(player.getInventory().getContents());
    }

    public boolean ready() {
        return state == State.READY;
    }

    // ---------- claim ----------

    /** Tries to take the player over, and applies the state if this server is the owner afterwards. */
    void claim() {
        if (state != State.WAITING || !attempt.isDone()) return;
        CompletableFuture<Optional<Doc>> next = context.storage().claim(uuid, token)
                .handle((claimed, error) -> error != null)
                // Whatever the answer was: only the token in a fresh copy tells who owns the player
                .thenCompose(unsure -> {
                    if (unsure) unsureClaim = true;
                    return context.storage().load(uuid);
                });
        attempt = next;
        next.thenAcceptAsync(doc -> {
            if (state == State.WAITING && Storage.holds(doc, token)) apply(doc.orElseThrow());
        }, context.mainThread());
    }

    private void apply(Doc doc) {
        int stored = doc.get(Fields.DATA_VERSION);
        if (stored > context.version()) {
            reject(SessionMessage.NEWER_VERSION);
            return;
        }
        if (stored == 0 && doc.find(Fields.IMPORT_ERROR).isPresent()) {
            reject(SessionMessage.IMPORT_FAILED);
            return;
        }
        Map<String, String> values = Fields.values(doc);
        try {
            if (stored > 0) {
                if (!PlayerItems.same(atJoin, player.getInventory().getContents())) {
                    context.log().warn("The inventory of {} was changed before the data was loaded. The change is lost. Plugins have"
                            + " to use PanSync.whenReady instead of PlayerJoinEvent.", player.getName());
                }
                if (player.isDead()) player.spigot().respawn();
                closeViewers();
                // Only the inventory is replaced, so nothing old may hide on the cursor or in the crafting field
                leftovers.remove();
                items.load(values);
                if (state != State.WAITING) return; // an event handler kicked the player
                playerValues.apply(values);
            }
        } catch (Exception | LinkageError e) {
            context.log().error("Could not load {}, the stored state stays untouched", player.getName(), e);
            reject(SessionMessage.LOAD_FAILED);
            return;
        }
        saves.continueFrom(doc, values);
        state = State.APPLIED;
        // The game counts what the player wears only in the next tick, and the maximum health depends on it
        Bukkit.getScheduler().runTaskLater(context.plugin(), () -> ready(values, doc.get(Fields.QUEUE)), 1);
    }

    private void ready(Map<String, String> values, List<String> queue) {
        if (state != State.APPLIED) return;
        playerValues.applyHealth(values);
        state = State.READY;
        if (values.isEmpty()) saves.saveSoon();
        else saves.saveLater();
        if (items.hiddenCount() > 0) {
            context.language().message(SessionMessage.HIDDEN_ITEMS).count(items.hiddenCount()).send(player);
        }
        Bukkit.getPluginManager().callEvent(new PanSyncReadyEvent(player));
        for (Consumer<Player> action : List.copyOf(whenReady)) {
            if (state != State.READY) return; // the one before kicked the player
            run(action);
        }
        whenReady.clear();
        gifts.deliver(queue);
    }

    public void whenReady(Consumer<Player> action) {
        if (state == State.READY) run(action);
        else whenReady.add(action);
    }

    private void run(Consumer<Player> action) {
        try {
            action.accept(player);
        } catch (RuntimeException | LinkageError e) {
            context.log().error("An action of another plugin failed for {}", player.getName(), e);
        }
    }

    private void reject(SessionMessage reason) {
        state = state == State.READY ? State.CLOSED : State.REJECTED;
        rejection = context.language().message(reason).component(player);
        player.kick(rejection);
    }

    // ---------- while the player is here ----------

    /** Once a second. */
    void tick() {
        long now = System.nanoTime();
        switch (state) {
            case WAITING -> {
                if (now - joined >= GIVE_UP_NANOS) reject(SessionMessage.NOT_RELEASED);
                else claim();
            }
            case READY -> {
                gifts.retry();
                saves.saveIfDue(now);
            }
            case REJECTED, CLOSED -> player.kick(rejection); // another plugin prevented the first one
            case APPLIED -> { }
        }
    }

    void died(PlayerDeathEvent event) {
        saves.died(event);
    }

    /** The owner in the database may have changed. A save finds out. */
    void verify() {
        if (state == State.READY) saves.saveNow();
    }

    /** New gifts are in the database. */
    void lookForGifts() {
        gifts.fetch();
    }

    private void saveSoon() {
        saves.saveSoon();
    }

    private void takenAway() {
        if (state == State.READY) reject(SessionMessage.TAKEN_AWAY);
    }

    /** Collects cursor and crafting field before the server drops them. */
    void collectLeftovers() {
        saves.addItemsWithoutRoom(leftovers.collect());
    }

    // ---------- end ----------

    /** As when a player leaves: other plugins empty their windows first, then the close event collects the rest. */
    void closeWindow() {
        player.closeInventory(InventoryCloseEvent.Reason.DISCONNECT);
        collectLeftovers();
    }

    /** Whoever else looks into the inventory could still take something out of it after the last save. */
    private void closeViewers() {
        for (Inventory inventory : List.of(player.getInventory(), player.getEnderChest())) {
            for (HumanEntity viewer : List.copyOf(inventory.getViewers())) {
                if (!viewer.equals(player)) viewer.closeInventory();
            }
        }
    }

    void quit() {
        closeViewers();
        collectLeftovers();
        State before = state;
        state = State.CLOSED;
        whenReady.clear();
        if (before == State.READY) saves.saveAndRelease();
        else if (before != State.CLOSED) letGo();
    }

    /** The state was never playable here: whatever was claimed goes back unchanged. */
    private void letGo() {
        attempt.whenComplete((doc, error) ->
                context.storage().giveBack(uuid, token, unsureClaim || error != null ? UNSURE_CLAIM_ROUNDS : 0));
    }

    /**
     * The server stops. Files first, the database afterwards.
     *
     * @return how to send it afterwards; there is no main thread for the answer any more
     */
    Supplier<CompletableFuture<?>> stop() {
        closeViewers();
        collectLeftovers();
        State before = state;
        state = State.CLOSED;
        if (before == State.READY) return saves.keepForStop();
        if (before == State.CLOSED) return () -> CompletableFuture.completedFuture(null);
        return () -> attempt.handle((doc, error) -> null)
                .thenCompose(v -> context.storage().release(uuid, token));
    }
}
