package de.kalypzo.pansync.paper.session;

import de.kalypzo.pantheon.language.MessageKey;
import de.kalypzo.pantheon.language.MessageType;

/** What players read when they are turned away, or when items stay hidden. */
public enum SessionMessage implements MessageKey {
    NOT_RELEASED("session.not-released", MessageType.ERROR),
    NEWER_VERSION("session.newer-version", MessageType.ERROR),
    LOAD_FAILED("session.load-failed", MessageType.ERROR),
    IMPORT_FAILED("session.import-failed", MessageType.ERROR),
    TAKEN_AWAY("session.taken-away", MessageType.ERROR),
    HIDDEN_ITEMS("session.hidden-items", MessageType.DEFAULT);

    private final String key;
    private final MessageType type;

    SessionMessage(String key, MessageType type) {
        this.key = key;
        this.type = type;
    }

    @Override
    public String key() {
        return key;
    }

    @Override
    public MessageType type() {
        return type;
    }
}
