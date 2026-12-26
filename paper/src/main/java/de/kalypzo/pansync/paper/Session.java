package de.kalypzo.pansync.paper;

import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.event.PanSyncDeliveredEvent;
import de.kalypzo.pansync.event.PanSyncReadyEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/** One player on this server from join to quit. Main thread only. */
final class Session {

    /** What all sessions share. */
    record Context(Plugin plugin, Storage storage, Executor mainThread, int version, Logger log) {}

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
    private static final long SAVE_NANOS = 60_000_000_000L;
    private static final long RETRY_NANOS = 5_000_000_000L;
    private static final int RECENT_SAVES = 20;
    private static final int UNSURE_CLAIM_ROUNDS = 30;

    final Player player;
    final String token = UUID.randomUUID().toString();

    private final Context context;
    private final UUID uuid;
    private final PlayerItems items;
    private final List<Consumer<Player>> whenReady = new ArrayList<>();
    private final @Nullable ItemStack[] atJoin;
    private final long joined = System.nanoTime();

    private State state = State.WAITING;
    private Component rejection = Component.empty();
    private CompletableFuture<?> attempt = CompletableFuture.completedFuture(null);
    private boolean unsureClaim;
    /** New gifts were announced and could not be fetched yet. */
    private boolean missedGifts;

    private long saveNo;
    private List<String> recent = List.of();
    /** What is certainly in the database. */
    private final Map<String, String> confirmed = new HashMap<>();
    private boolean saving;
    private long nextSave;
    private @Nullable PlayerDeathEvent death;

    /** Gifts without room, or unreadable here. */
    private final Map<String, String> waitingGifts = new LinkedHashMap<>();
    /** Gifts that are in the inventory: never again in this session. */
    private final Set<String> taken = new HashSet<>();
    /** Of those, the ones the database still lists. */
    private final Set<String> toRemove = new LinkedHashSet<>();
    private final List<ItemStack> homeless = new ArrayList<>();

    Session(Player player, Context context) {
        this.player = player;
        this.uuid = player.getUniqueId();
        this.context = context;
        this.items = new PlayerItems(player, context.version, context.log);
        this.atJoin = PlayerItems.copy(player.getInventory().getContents());
    }

    boolean ready() {
        return state == State.READY;
    }

    // ---------- claim ----------

    /** Tries to take the player over, and applies the state if this server is the owner afterwards. */
    void claim() {
        if (state != State.WAITING || !attempt.isDone()) return;
        CompletableFuture<Optional<Doc>> next = context.storage.claim(uuid, token)
                .handle((claimed, error) -> error != null)
                // Whatever the answer was: only the token in a fresh copy tells who owns the player
                .thenCompose(unsure -> {
                    if (unsure) unsureClaim = true;
                    return context.storage.load(uuid);
                });
        attempt = next;
        next.thenAcceptAsync(doc -> {
            if (state == State.WAITING && Storage.holds(doc, token)) apply(doc.orElseThrow());
        }, context.mainThread);
    }

    private void apply(Doc doc) {
        int stored = doc.get(Fields.DATA_VERSION);
        if (stored > context.version) {
            reject(Messages.NEWER_VERSION);
            return;
        }
        saveNo = doc.get(Fields.SAVE_NO);
        recent = doc.get(Fields.RECENT);
        Map<String, String> values = Fields.values(doc);
        try {
            if (stored > 0) {
                if (!PlayerItems.same(atJoin, player.getInventory().getContents())) {
                    context.log.warning("The inventory of " + player.getName() + " was changed before the data was loaded."
                            + " The change is lost. Plugins have to use PanSync.whenReady instead of PlayerJoinEvent.");
                }
                if (player.isDead()) player.spigot().respawn();
                closeViewers();
                // Only the inventory is replaced, so nothing old may hide on the cursor or in the crafting field
                Leftovers.remove(player);
                items.load(values);
                if (state != State.WAITING) return; // an event handler kicked the player
                PlayerValues.apply(player, values);
            }
        } catch (Exception | LinkageError e) {
            context.log.log(Level.SEVERE, "Could not load " + player.getName() + ", the stored state stays untouched", e);
            reject(Messages.LOAD_FAILED);
            return;
        }
        confirmed.putAll(values);
        state = State.APPLIED;
        // The game counts what the player wears only in the next tick, and the maximum health depends on it
        Bukkit.getScheduler().runTaskLater(context.plugin, () -> ready(values, doc.get(Fields.QUEUE)), 1);
    }

    private void ready(Map<String, String> values, List<String> gifts) {
        if (state != State.APPLIED) return;
        PlayerValues.applyHealth(player, values);
        state = State.READY;
        nextSave = System.nanoTime() + (values.isEmpty() ? 0 : SAVE_NANOS);
        if (items.kept() > 0) player.sendMessage(Messages.unreadable(items.kept()));
        Bukkit.getPluginManager().callEvent(new PanSyncReadyEvent(player));
        for (Consumer<Player> action : List.copyOf(whenReady)) {
            if (state != State.READY) return; // the one before kicked the player
            run(action);
        }
        whenReady.clear();
        deliver(gifts);
    }

    void whenReady(Consumer<Player> action) {
        if (state == State.READY) run(action);
        else whenReady.add(action);
    }

    private void run(Consumer<Player> action) {
        try {
            action.accept(player);
        } catch (RuntimeException | LinkageError e) {
            context.log.log(Level.SEVERE, "An action of another plugin failed for " + player.getName(), e);
        }
    }

    private void reject(Component reason) {
        state = state == State.READY ? State.CLOSED : State.REJECTED;
        rejection = reason;
        player.kick(reason);
    }

    // ---------- while the player is here ----------

    /** Once a second. */
    void tick() {
        long now = System.nanoTime();
        switch (state) {
            case WAITING -> {
                if (now - joined >= GIVE_UP_NANOS) reject(Messages.NOT_RELEASED);
                else claim();
            }
            case READY -> {
                if (missedGifts) lookForGifts();
                if (!waitingGifts.isEmpty()) deliver(List.copyOf(waitingGifts.values()));
                if (!saving && now - nextSave >= 0) save(false, false);
            }
            case REJECTED, CLOSED -> player.kick(rejection); // another plugin prevented the first one
            case APPLIED -> { }
        }
    }

    void died(PlayerDeathEvent event) {
        death = event;
    }

    /** The owner in the database may have changed. The next save finds out. */
    void verify() {
        if (state == State.READY) save(false, true);
    }

    /** New gifts are in the database. */
    void lookForGifts() {
        missedGifts = state != State.READY;
        if (missedGifts) return;
        context.storage.load(uuid).whenCompleteAsync((doc, error) -> {
            if (error != null) missedGifts = true;
            else if (state == State.READY && Storage.holds(doc, token)) deliver(doc.orElseThrow().get(Fields.QUEUE));
        }, context.mainThread);
    }

    /** @param gifts from a copy that was read while the player belonged to this server */
    private void deliver(Collection<String> gifts) {
        boolean any = false;
        for (String gift : gifts) {
            if (state != State.READY) return; // an event handler kicked the player
            if (taken.contains(gift)) continue;
            int space = gift.indexOf(' ');
            String key = gift.substring(0, space);
            ItemStack item;
            try {
                item = ItemCodec.read(ItemCodec.decode(gift.substring(space + 1)), context.version);
            } catch (ItemCodec.UnreadableException e) {
                if (waitingGifts.put(key, gift) == null) {
                    context.log.warning("Gift " + key + " for " + player.getName() + " cannot be read here, it waits: "
                            + e.getMessage());
                }
                continue;
            }
            if (!PlayerItems.fits(player.getInventory(), item)) {
                waitingGifts.put(key, gift);
                continue;
            }
            waitingGifts.remove(key);
            taken.add(gift);
            toRemove.add(gift);
            player.getInventory().addItem(item.clone());
            any = true;
            Bukkit.getPluginManager().callEvent(new PanSyncDeliveredEvent(player, key, item));
        }
        if (any) nextSave = System.nanoTime(); // with the next tick, or later if one is on its way
    }

    /** Collects cursor and crafting field before the server drops them. */
    void collectLeftovers() {
        homeless.addAll(Leftovers.collect(player));
    }

    // ---------- save ----------

    private Save capture(boolean release) {
        Map<String, String> values = PlayerValues.capture(player, death);
        items.capture(values);
        String id = UUID.randomUUID().toString();
        List<String> ids = new ArrayList<>(recent);
        ids.add(id);
        recent = List.copyOf(ids.subList(Math.max(0, ids.size() - RECENT_SAVES), ids.size()));
        List<String> queue = new ArrayList<>();
        for (ItemStack item : homeless) {
            for (ItemCodec.Stored part : ItemCodec.parts(PlayerContainer.INVENTORY, 0, item, context.log)) {
                queue.add("pansync:leftover/" + id + "/" + queue.size() + " " + ItemCodec.encode(part.data()));
            }
        }
        return new Save(uuid, token, ++saveNo, id, context.version, values, recent, queue, List.copyOf(toRemove), release);
    }

    private void save(boolean release, boolean always) {
        Save save = capture(release);
        List<String> changed = new ArrayList<>();
        save.values().forEach((name, value) -> {
            if (!value.equals(confirmed.get(name))) changed.add(name);
        });
        if (release) context.storage.keep(save); // a crash before the answer must not cost a player who left
        nextSave = System.nanoTime() + SAVE_NANOS;
        if (!always && !release && changed.isEmpty() && save.taken().isEmpty()) return;
        // Until the answer is there nobody knows what the database contains
        changed.forEach(confirmed::remove);
        saving = true;
        context.storage.save(save, changed).whenCompleteAsync((outcome, error) -> saved(save, changed, outcome, error),
                context.mainThread);
    }

    private void saved(Save save, List<String> changed, Storage.@Nullable Outcome outcome, @Nullable Throwable error) {
        boolean newest = save.no() == saveNo;
        if (newest) saving = false;
        if (outcome == Storage.Outcome.SAVED) {
            save.taken().forEach(toRemove::remove);
            if (newest) for (String name : changed) confirmed.put(name, save.values().get(name));
        } else if (outcome == Storage.Outcome.LOST && state == State.READY) {
            reject(Messages.TAKEN_AWAY);
        } else if (error != null) {
            context.log.warning("No answer to a save of " + player.getName() + ", it is repeated: " + error);
            if (newest) nextSave = System.nanoTime() + RETRY_NANOS;
        }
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
        if (before == State.READY) save(true, true);
        else if (before != State.CLOSED) letGo();
    }

    /** The state was never playable here: whatever was claimed goes back unchanged. */
    private void letGo() {
        attempt.whenComplete((doc, error) ->
                context.storage.giveBack(uuid, token, unsureClaim || error != null ? UNSURE_CLAIM_ROUNDS : 0));
    }

    /**
     * The server stops. Writes the state into a file first.
     *
     * @return how to send it afterwards; there is no main thread for the answer any more
     */
    java.util.function.Supplier<CompletableFuture<?>> stop() {
        closeViewers();
        collectLeftovers();
        State before = state;
        state = State.CLOSED;
        if (before == State.READY) {
            Save save = capture(true);
            context.storage.keep(save);
            return () -> context.storage.save(save, save.values().keySet());
        }
        if (before == State.CLOSED) return () -> CompletableFuture.completedFuture(null);
        return () -> attempt.handle((doc, error) -> null)
                .thenCompose(v -> context.storage.release(uuid, token));
    }
}
