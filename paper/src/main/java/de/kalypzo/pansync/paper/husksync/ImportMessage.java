package de.kalypzo.pansync.paper.husksync;

import de.kalypzo.pantheon.language.MessageKey;
import de.kalypzo.pantheon.language.MessageType;

/** The answers of {@code /pansync import}. The report itself is only for the log and stays in the code. */
public enum ImportMessage implements MessageKey {
    STARTED("import.started", MessageType.DEFAULT),
    CHECK_STARTED("import.check-started", MessageType.DEFAULT),
    RUNNING("import.running", MessageType.DENY),
    CONFIRM_SKIP("import.confirm-skip", MessageType.DEFAULT),
    CONFIG_FOUND("import.config-found", MessageType.DEFAULT),
    SKIPPED("import.skipped", MessageType.SUCCESS),
    ALREADY_SETTLED("import.already-settled", MessageType.DENY),
    PLAYER_SKIPPED("import.player-skipped", MessageType.SUCCESS),
    PLAYER_NOT_FAILED("import.player-not-failed", MessageType.DENY),
    ACCEPTED("import.accepted", MessageType.SUCCESS);

    private final String key;
    private final MessageType type;

    ImportMessage(String key, MessageType type) {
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
