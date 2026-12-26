package de.kalypzo.pansync.paper.husksync;

import net.kyori.adventure.nbt.CompoundBinaryTag;

/** What only a running server can tell. */
public interface ImportServer {

    /** The item in the form of this version. Fails if it cannot be read here. */
    CompoundBinaryTag lift(CompoundBinaryTag item) throws Exception;

    /** Fails if the PDC would not come back the same. */
    void checkPdc(byte[] pdc) throws Exception;
}
