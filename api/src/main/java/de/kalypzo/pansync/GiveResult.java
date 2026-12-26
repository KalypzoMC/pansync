package de.kalypzo.pansync;

/** What became of {@link PanSync#give}. */
public enum GiveResult {
    /** Stored; it arrives once the player is ready and has room. */
    QUEUED,
    /** This key was used for this player before, nothing happened. */
    ALREADY_GIVEN
}
