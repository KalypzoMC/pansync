package de.kalypzo.pansync.paper.item;

/** Why an item cannot be read completely. */
public final class UnreadableItemException extends Exception {

    public UnreadableItemException(String message) {
        super(message);
    }
}
