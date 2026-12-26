package de.kalypzo.pansync.paper;

import de.kalypzo.pantheon.language.MessageKey;
import de.kalypzo.pantheon.language.MessageType;

/** While nobody may join, and the answers of {@code /pansync release}. */
public enum PanSyncMessage implements MessageKey {
    STARTING("closed.starting", MessageType.ERROR),
    NOT_IMPORTED("closed.not-imported", MessageType.ERROR),
    RESTART("closed.restart", MessageType.ERROR),
    RELEASE_FREE("release.free", MessageType.DENY),
    RELEASE_CONFIRM("release.confirm", MessageType.DEFAULT),
    RELEASE_DONE("release.done", MessageType.SUCCESS),
    RELEASE_CHANGED("release.changed", MessageType.DENY),
    RELEASE_NO_ANSWER("release.no-answer", MessageType.ERROR);

    private final String key;
    private final MessageType type;

    PanSyncMessage(String key, MessageType type) {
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
