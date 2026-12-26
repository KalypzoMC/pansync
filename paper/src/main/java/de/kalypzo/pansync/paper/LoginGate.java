package de.kalypzo.pansync.paper;

import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.jspecify.annotations.Nullable;

/**
 * Keeps everybody out until panSync is ready. Must not mention a class of Pantheon: Paper registers no listener whose
 * class names a missing one.
 */
final class LoginGate implements Listener {

    private volatile @Nullable Component reason;

    LoginGate(Component reason) {
        this.reason = reason;
    }

    void close(Component reason) {
        this.reason = reason;
    }

    void open() {
        reason = null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    void preLogin(AsyncPlayerPreLoginEvent event) {
        Component reason = this.reason;
        if (reason != null) event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }
}
