package de.kalypzo.pansync;

import de.kalypzo.pansync.spi.PanSyncProvider;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entry point of the panSync API. Needs {@code depend: [panSync]} in the {@code plugin.yml}.
 *
 * <p>Used the normal way it can neither duplicate nor lose items.
 */
public interface PanSync {

    /**
     * The instance for the given plugin. Any thread.
     *
     * @throws IllegalStateException if panSync is not running
     */
    static PanSync get(JavaPlugin plugin) {
        return PanSyncProvider.get(plugin);
    }

    /**
     * Runs {@code action} on the main thread as soon as the player's data is loaded: at once if it already is, never
     * if the player leaves before that. At most once. Main thread only.
     *
     * <pre>{@code sync.whenReady(player, p -> p.getInventory().addItem(kit));}</pre>
     */
    void whenReady(Player player, Consumer<Player> action);

    /** Whether the player's data is loaded and belongs to this server. Main thread only. */
    boolean isReady(Player player);

    /**
     * Gives an item to a player, no matter whether they are here, on another server or offline. It is stored safely in
     * their data and moves into the inventory once they are ready and have room.
     *
     * <p>The same key never gives the item twice, so after a failure simply call it again with the same key. Any
     * thread; the future completes on any thread.
     *
     * <pre>{@code sync.give(uuid, "foundation:certificate/42", certificate)
     *     .thenAccept(result -> log(result));}</pre>
     *
     * @param key  identifies this one gift, for example {@code plugin:purpose/id}, without spaces
     * @param item copied, may be changed afterwards
     * @return fails if the database cannot be reached; the item may or may not have been stored then
     * @throws IllegalArgumentException if the key contains spaces, or the item is empty or cannot be stored
     */
    CompletableFuture<GiveResult> give(UUID player, String key, ItemStack item);

    /**
     * The last saved state, also of offline players. For a player who is online it can be up to a minute old. Any
     * thread; the future completes on any thread.
     *
     * @return empty if panSync knows nothing about the player; fails if the database cannot be reached
     */
    CompletableFuture<Optional<PlayerState>> load(UUID player);
}
