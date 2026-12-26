package de.kalypzo.pansync.paper;

import de.kalypzo.pantheon.Pantheon;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/**
 * The plugin. Until everything is ready it lets nobody in: a player with an old inventory is worse than no player.
 *
 * <p>Must not mention a class of Pantheon, like {@link LoginGate}: without Pantheon Java could not load it, and then
 * everybody would get in.
 */
public final class PanSyncPlugin extends JavaPlugin {

    /** Not in the language files, because it is Pantheon that reads them. */
    private static final Component NO_PANTHEON =
            Component.text("Der Server kann gerade keine Spielerdaten laden. Bitte versuche es später noch einmal.");

    private final LoginGate gate = new LoginGate(NO_PANTHEON);
    private @Nullable PanSyncRuntime runtime;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(gate, this); // first, so that nobody slips through a failed start
        // Only after a reload: what they changed without panSync belongs to nobody
        for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) player.kick(NO_PANTHEON);
        if (getServer().getPluginManager().getPlugin("Pantheon") == null) {
            getSLF4JLogger().error("Pantheon is missing. Nobody can join.");
            return;
        }
        try {
            runtime = new PanSyncRuntime(this, gate);
            runtime.start();
        } catch (RuntimeException | LinkageError e) {
            getSLF4JLogger().error("panSync could not start. Nobody can join.", e);
        }
    }

    @Override
    public void onDisable() {
        if (runtime != null) runtime.stop();
    }
}
