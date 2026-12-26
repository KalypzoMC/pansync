package de.kalypzo.pansync.paper.session;

import de.kalypzo.pansync.event.PanSyncDeliveredEvent;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.UnreadableItemException;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Gift;
import de.kalypzo.pansync.paper.storage.Storage;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Hands a player the gifts that wait in the database, each one once. Main thread. */
final class SessionGifts {

    private final Player player;
    private final String token;
    private final SessionContext context;
    private final BooleanSupplier ready;
    private final Runnable saveSoon;

    /** New gifts were announced and could not be fetched yet. */
    private boolean missed;
    /** Gifts without room, or unreadable here, by their key. */
    private final Map<String, Gift> waiting = new LinkedHashMap<>();
    /** Gifts that are in the inventory: never again in this session. */
    private final Set<String> delivered = new HashSet<>();
    /** Of those, the ones the database still lists. */
    private final Set<String> stillInDatabase = new LinkedHashSet<>();

    /**
     * @param ready    whether the player may get something now
     * @param saveSoon called once something was delivered
     */
    SessionGifts(Player player, String token, SessionContext context, BooleanSupplier ready, Runnable saveSoon) {
        this.player = player;
        this.token = token;
        this.context = context;
        this.ready = ready;
        this.saveSoon = saveSoon;
    }

    /** New gifts are in the database. */
    void fetch() {
        missed = !ready.getAsBoolean();
        if (missed) return;
        context.storage().load(player.getUniqueId()).whenCompleteAsync((doc, error) -> {
            if (error != null) missed = true;
            else if (ready.getAsBoolean() && Storage.holds(doc, token)) deliver(doc.orElseThrow().get(Fields.QUEUE));
        }, context.mainThread());
    }

    /** Once a second: what did not work before. */
    void retry() {
        if (missed) fetch();
        if (!waiting.isEmpty()) deliver(waiting.values().stream().map(Gift::text).toList());
    }

    /** @param gifts from a copy that was read while the player belonged to this server */
    void deliver(Collection<String> gifts) {
        boolean any = false;
        for (String text : gifts) {
            if (!ready.getAsBoolean()) return; // an event handler kicked the player
            if (delivered.contains(text)) continue;
            Gift gift = Gift.parse(text);
            ItemStack item;
            try {
                item = ItemCodec.read(ItemCodec.decode(gift.item()), context.version());
            } catch (UnreadableItemException e) {
                if (waiting.put(gift.key(), gift) == null) {
                    context.log().warn("Gift {} for {} cannot be read here, it waits: {}", gift.key(), player.getName(),
                            e.getMessage());
                }
                continue;
            }
            if (!PlayerItems.fits(player.getInventory(), item)) {
                waiting.put(gift.key(), gift);
                continue;
            }
            waiting.remove(gift.key());
            delivered.add(text);
            stillInDatabase.add(text);
            player.getInventory().addItem(item.clone());
            any = true;
            Bukkit.getPluginManager().callEvent(new PanSyncDeliveredEvent(player, gift.key(), item));
        }
        if (any) saveSoon.run();
    }

    /** Delivered gifts the next save has to remove from the database. */
    List<String> toRemove() {
        return List.copyOf(stillInDatabase);
    }

    void removed(Collection<String> gifts) {
        gifts.forEach(stillInDatabase::remove);
    }
}
