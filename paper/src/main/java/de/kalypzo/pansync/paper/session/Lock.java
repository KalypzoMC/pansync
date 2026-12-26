package de.kalypzo.pansync.paper.session;

import java.util.List;
import java.util.function.Predicate;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.event.inventory.InventoryInteractEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

/** Nothing a player does counts before the data is loaded. */
public final class Lock implements Listener {

    private static final List<Class<? extends Event>> FORBIDDEN = List.of(
            PlayerMoveEvent.class, PlayerCommandPreprocessEvent.class, PlayerDropItemEvent.class,
            PlayerInteractEvent.class, PlayerInteractEntityEvent.class, PlayerInteractAtEntityEvent.class,
            PlayerArmorStandManipulateEvent.class, PlayerItemConsumeEvent.class, PlayerItemHeldEvent.class,
            com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent.class,
            PlayerSwapHandItemsEvent.class, PlayerPickupArrowEvent.class, EntityPickupItemEvent.class,
            io.papermc.paper.event.player.PlayerPickBlockEvent.class,
            io.papermc.paper.event.player.PlayerPickEntityEvent.class,
            com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent.class,
            com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent.class,
            InventoryClickEvent.class, InventoryDragEvent.class, InventoryOpenEvent.class,
            BlockBreakEvent.class, BlockDamageEvent.class, BlockPlaceEvent.class,
            EntityDamageEvent.class, EntityShootBowEvent.class, ProjectileLaunchEvent.class, EntityMountEvent.class,
            FoodLevelChangeEvent.class);

    private final Predicate<Player> locked;

    private Lock(Predicate<Player> locked) {
        this.locked = locked;
    }

    public static void register(Plugin plugin, Predicate<Player> locked) {
        Lock lock = new Lock(locked);
        for (Class<? extends Event> type : FORBIDDEN) {
            plugin.getServer().getPluginManager().registerEvent(type, lock, EventPriority.LOWEST,
                    (listener, event) -> lock.check(event), plugin);
        }
        plugin.getServer().getPluginManager().registerEvent(PlayerKickEvent.class, lock, EventPriority.LOWEST,
                (listener, event) -> lock.floating((PlayerKickEvent) event), plugin);
    }

    private void check(Event event) {
        Player attacker = event instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player p ? p : null;
        Player actor = actor(event);
        // Somebody else at the old inventory of a waiting player
        Inventory inventory = event instanceof InventoryEvent e ? e.getInventory() : null;
        Player owner = inventory != null && inventory.getHolder(false) instanceof Player p ? p : null;
        if (actor != null && locked.test(actor) || owner != null && locked.test(owner) || attacker != null && locked.test(attacker)) {
            ((Cancellable) event).setCancelled(true);
        }
    }

    private static @Nullable Player actor(Event event) {
        Entity entity = switch (event) {
            case PlayerEvent e -> e.getPlayer();
            case InventoryInteractEvent e -> e.getWhoClicked();
            case InventoryOpenEvent e -> e.getPlayer();
            case BlockBreakEvent e -> e.getPlayer();
            case BlockDamageEvent e -> e.getPlayer();
            case BlockPlaceEvent e -> e.getPlayer();
            case ProjectileLaunchEvent e -> e.getEntity().getShooter() instanceof Player p ? p : null;
            case EntityEvent e -> e.getEntity();
            default -> null;
        };
        return entity instanceof Player player ? player : null;
    }

    /** Who may not move hangs in the air. */
    private void floating(PlayerKickEvent event) {
        boolean flying = event.getCause() == PlayerKickEvent.Cause.FLYING_PLAYER
                || event.getCause() == PlayerKickEvent.Cause.FLYING_VEHICLE;
        if (flying && locked.test(event.getPlayer())) event.setCancelled(true);
    }
}
