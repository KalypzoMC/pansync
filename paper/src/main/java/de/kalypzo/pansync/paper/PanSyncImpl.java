package de.kalypzo.pansync.paper;

import de.kalypzo.pansync.GiveResult;
import de.kalypzo.pansync.PanSync;
import de.kalypzo.pansync.PlayerState;
import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.session.PlayerItems;
import de.kalypzo.pansync.paper.session.Session;
import de.kalypzo.pansync.paper.session.Sessions;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Storage;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** The API for one plugin. */
record PanSyncImpl(JavaPlugin plugin, Sessions sessions, Storage storage, int version) implements PanSync {

    @Override
    public void whenReady(Player player, Consumer<Player> action) {
        Session session = sessions.get(player);
        if (session == null) {
            if (!player.isOnline()) return;
            throw new IllegalStateException(player.getName() + " has not joined yet, call whenReady from PlayerJoinEvent on");
        }
        session.whenReady(p -> {
            if (plugin.isEnabled()) action.accept(p);
        });
    }

    @Override
    public boolean isReady(Player player) {
        Session session = sessions.get(player);
        return session != null && session.ready();
    }

    @Override
    public CompletableFuture<GiveResult> give(UUID player, String key, ItemStack item) {
        if (key.isEmpty() || key.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("The key must not be empty or contain spaces: '" + key + "'");
        }
        if (item.isEmpty()) throw new IllegalArgumentException("The item is empty");
        byte[] data;
        try {
            data = item.serializeAsBytes();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Minecraft cannot store this item, is a stack bigger than 99?", e);
        }
        return storage.give(player, key, ItemCodec.encode(data));
    }

    @Override
    public CompletableFuture<Optional<PlayerState>> load(UUID player) {
        return storage.load(player).thenApply(found -> found.filter(doc -> doc.get(Fields.DATA_VERSION) > 0)
                .map(doc -> PlayerItems.state(Fields.values(doc), version)));
    }
}
