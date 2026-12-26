package de.kalypzo.pansync.paper.item;

import de.kalypzo.pansync.PlayerContainer;
import de.kalypzo.pansync.UnreadableItem;
import net.kyori.adventure.nbt.CompoundBinaryTag;

/** An item in stored form. */
public record StoredItem(PlayerContainer container, int slot, byte[] data) {

    public UnreadableItem describe(CompoundBinaryTag item, String reason) {
        return new UnreadableItem(container, slot, ItemNbt.text(item), ItemNbt.bytes(item), reason);
    }
}
