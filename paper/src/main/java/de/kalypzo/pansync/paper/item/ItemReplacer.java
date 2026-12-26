package de.kalypzo.pansync.paper.item;

import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.jspecify.annotations.Nullable;

/** Asked for each unreadable item; {@code null} keeps it. */
@FunctionalInterface
public interface ItemReplacer {
    @Nullable CompoundBinaryTag replace(CompoundBinaryTag item, String reason);
}
