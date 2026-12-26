package de.kalypzo.pansync.paper.item;

import net.kyori.adventure.nbt.CompoundBinaryTag;

/** Reads an item on this server and returns it in the form of the current version. */
@FunctionalInterface
public interface ItemReader {
    CompoundBinaryTag read(CompoundBinaryTag item) throws Exception;
}
