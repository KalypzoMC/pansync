package de.kalypzo.pansync.spi;

import de.kalypzo.pansync.PanSync;
import java.util.function.Function;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

/** Registration point for the panSync plugin. */
public final class PanSyncProvider {

    private static volatile @Nullable Function<JavaPlugin, PanSync> factory;

    private PanSyncProvider() {}

    public static void register(Function<JavaPlugin, PanSync> factory) {
        PanSyncProvider.factory = factory;
    }

    public static void unregister() {
        factory = null;
    }

    public static PanSync get(JavaPlugin plugin) {
        Function<JavaPlugin, PanSync> current = factory;
        if (current == null) {
            throw new IllegalStateException("panSync is not running. Is \"depend: [panSync]\" in the plugin.yml?");
        }
        return current.apply(plugin);
    }
}
