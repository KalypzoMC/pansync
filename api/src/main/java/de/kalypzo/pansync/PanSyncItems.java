package de.kalypzo.pansync;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BundleContents;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** Helpers for items, also for those panSync never sees. */
public final class PanSyncItems {

    /** Vanilla nests a bundle in a bundle at most 16 deep. */
    private static final int MAX_DEPTH = 16;
    private static final Logger LOGGER = Logger.getLogger("panSync");

    private PanSyncItems() {}

    /**
     * Applies {@code fn} to the item and to everything inside shulker boxes, other containers and bundles, from the
     * inside out. The function only ever sees single items. Slots and order stay the same, and a box is only rewritten
     * if something in it changed.
     *
     * <p>If the function throws or returns {@code null} or an empty item, that one item stays as it was and the error is
     * logged. The thread is the caller's.
     *
     * <pre>{@code event.setItem(PanSyncItems.update(item, i -> registry.resolve(i).orElse(i)));}</pre>
     *
     * @param fn gets a copy it may change
     * @return {@code item} itself if nothing changed, otherwise a new item
     */
    public static ItemStack update(ItemStack item, UnaryOperator<ItemStack> fn) {
        return update(item, fn, 0);
    }

    private static ItemStack update(ItemStack item, UnaryOperator<ItemStack> fn, int depth) {
        if (item.isEmpty()) return item;
        ItemStack current = item;
        if (depth < MAX_DEPTH) {
            ItemContainerContents box = item.getData(DataComponentTypes.CONTAINER);
            List<ItemStack> changed = box == null ? null : updateAll(box.contents(), fn, depth + 1);
            if (changed != null) {
                current = item.clone();
                current.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(changed));
            }
            BundleContents bundle = item.getData(DataComponentTypes.BUNDLE_CONTENTS);
            changed = bundle == null ? null : updateAll(bundle.contents(), fn, depth + 1);
            if (changed != null) {
                current = current == item ? item.clone() : current;
                current.setData(DataComponentTypes.BUNDLE_CONTENTS, BundleContents.bundleContents(changed));
            }
        }
        ItemStack result = apply(current, fn);
        return result.equals(current) ? current : result;
    }

    /** The new contents, or {@code null} if nothing changed. */
    private static @Nullable List<ItemStack> updateAll(List<ItemStack> contents, UnaryOperator<ItemStack> fn, int depth) {
        List<ItemStack> out = new ArrayList<>(contents.size());
        boolean changed = false;
        for (ItemStack inner : contents) {
            ItemStack updated = update(inner, fn, depth);
            changed |= updated != inner;
            out.add(updated);
        }
        return changed ? out : null;
    }

    private static ItemStack apply(ItemStack item, UnaryOperator<ItemStack> fn) {
        try {
            ItemStack result = fn.apply(item.clone());
            if (result != null && !result.isEmpty()) return result;
            LOGGER.warning("An update returned no item for " + item.getType().getKey() + ", it stays as it was");
        } catch (RuntimeException | LinkageError e) {
            LOGGER.log(Level.SEVERE, "An update failed for " + item.getType().getKey() + ", it stays as it was", e);
        }
        return item;
    }
}
