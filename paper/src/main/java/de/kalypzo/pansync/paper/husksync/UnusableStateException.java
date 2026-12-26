package de.kalypzo.pansync.paper.husksync;

/** The state cannot be taken over without losing something. */
final class UnusableStateException extends Exception {

    UnusableStateException(String message) {
        super(message);
    }
}
