package de.kalypzo.pansync.paper.session;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.StoredItem;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Gift;
import de.kalypzo.pansync.paper.storage.Save;
import de.kalypzo.pansync.paper.storage.SaveOutcome;
import de.kalypzo.pantheon.data.Doc;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** Captures the state of a player and gets it into the database. Main thread. */
final class SessionSaves {

    private static final long SAVE_NANOS = 60_000_000_000L;
    private static final long RETRY_NANOS = 5_000_000_000L;
    private static final int RECENT_SAVES = 20;

    private final Player player;
    private final String token;
    private final SessionContext context;
    private final PlayerItems items;
    private final PlayerValues playerValues;
    private final SessionGifts gifts;
    private final Runnable playerLost;

    private long saveNo;
    /** Ids of the last saves. */
    private List<String> recent = List.of();
    /** What is certainly in the database. */
    private final Map<String, String> confirmed = new HashMap<>();
    private boolean saving;
    private long nextSave;
    private @Nullable PlayerDeathEvent death;
    /** Come back as gifts. */
    private final List<ItemStack> itemsWithoutRoom = new ArrayList<>();

    /** @param playerLost called when the database refused a save because the player belongs to another server */
    SessionSaves(Player player, String token, SessionContext context, PlayerItems items, PlayerValues playerValues,
                 SessionGifts gifts, Runnable playerLost) {
        this.player = player;
        this.token = token;
        this.context = context;
        this.items = items;
        this.playerValues = playerValues;
        this.gifts = gifts;
        this.playerLost = playerLost;
    }

    /** Goes on from the state that was loaded. */
    void continueFrom(Doc doc, Map<String, String> values) {
        saveNo = doc.get(Fields.SAVE_NO);
        recent = doc.get(Fields.RECENT);
        confirmed.putAll(values);
    }

    /** How a dead player would respawn. */
    void died(PlayerDeathEvent event) {
        death = event;
    }

    void addItemsWithoutRoom(Collection<ItemStack> found) {
        itemsWithoutRoom.addAll(found);
    }

    // ---------- when ----------

    /** With the next tick, or later if one is on its way. */
    void saveSoon() {
        nextSave = System.nanoTime();
    }

    void saveLater() {
        nextSave = System.nanoTime() + SAVE_NANOS;
    }

    /** @param now when the tick began, so that a gift from the same tick waits for the next one */
    void saveIfDue(long now) {
        if (!saving && now - nextSave >= 0) saveIfChanged();
    }

    // ---------- save ----------

    private void saveIfChanged() {
        Save save = capture(false);
        List<String> changed = changed(save);
        saveLater();
        if (!changed.isEmpty() || !save.taken().isEmpty()) send(save, changed);
    }

    /** Even without a change: the answer tells whether the player still belongs to this server. */
    void saveNow() {
        Save save = capture(false);
        saveLater();
        send(save, changed(save));
    }

    /** The player leaves. */
    void saveAndRelease() {
        Save save = capture(true);
        context.storage().keepAsFile(save); // a crash before the answer must not cost a player who left
        saveLater();
        send(save, changed(save));
    }

    /**
     * The server stops. Writes the state into a file first.
     *
     * @return how to send it afterwards; there is no main thread for the answer any more
     */
    Supplier<CompletableFuture<?>> keepForStop() {
        Save save = capture(true);
        context.storage().keepAsFile(save);
        return () -> context.storage().save(save, save.values().keySet());
    }

    private Save capture(boolean release) {
        Map<String, String> values = playerValues.capture(death);
        items.capture(values);
        String id = UUID.randomUUID().toString();
        List<String> ids = new ArrayList<>(recent);
        ids.add(id);
        recent = List.copyOf(ids.subList(Math.max(0, ids.size() - RECENT_SAVES), ids.size()));
        List<String> queue = new ArrayList<>();
        for (ItemStack item : itemsWithoutRoom) {
            for (StoredItem part : ItemCodec.parts(PlayerContainer.INVENTORY, 0, item, context.log())) {
                queue.add(new Gift("pansync:leftover/" + id + "/" + queue.size(), ItemCodec.encode(part.data())).text());
            }
        }
        return new Save(player.getUniqueId(), token, ++saveNo, id, context.version(), values, recent, queue,
                gifts.toRemove(), release);
    }

    private List<String> changed(Save save) {
        List<String> changed = new ArrayList<>();
        save.values().forEach((name, value) -> {
            if (!value.equals(confirmed.get(name))) changed.add(name);
        });
        return changed;
    }

    private void send(Save save, List<String> changed) {
        // Until the answer is there nobody knows what the database contains
        changed.forEach(confirmed::remove);
        saving = true;
        context.storage().save(save, changed).whenCompleteAsync((outcome, error) -> answered(save, changed, outcome, error),
                context.mainThread());
    }

    private void answered(Save save, List<String> changed, @Nullable SaveOutcome outcome, @Nullable Throwable error) {
        boolean newest = save.no() == saveNo;
        if (newest) saving = false;
        if (outcome == SaveOutcome.SAVED) {
            gifts.removed(save.taken());
            if (newest) for (String name : changed) confirmed.put(name, save.values().get(name));
        } else if (outcome == SaveOutcome.LOST) {
            playerLost.run();
        } else if (error != null) {
            context.log().warn("No answer to a save of {}, it is repeated: {}", player.getName(), error.toString());
            if (newest) nextSave = System.nanoTime() + RETRY_NANOS;
        }
    }
}
