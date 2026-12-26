package de.kalypzo.pansync.paper.storage;

/** What became of a save that got an answer. */
public enum SaveOutcome {
    SAVED,
    /** Refused, because a newer save of the same session was faster. */
    SUPERSEDED,
    /** The player no longer belonged to this server. The state is in the folder "late". */
    LOST
}
