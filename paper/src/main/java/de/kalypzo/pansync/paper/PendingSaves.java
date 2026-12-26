package de.kalypzo.pansync.paper;

import de.kalypzo.pansync.paper.session.Sessions;
import de.kalypzo.pansync.paper.storage.Recovery;
import java.util.concurrent.CompletableFuture;

/** Repeats the saves of players who are gone, one round after the other. */
final class PendingSaves implements Runnable {

    private final Recovery recovery;
    private final Sessions sessions;
    private CompletableFuture<?> round = CompletableFuture.completedFuture(null);

    PendingSaves(Recovery recovery, Sessions sessions) {
        this.recovery = recovery;
        this.sessions = sessions;
    }

    @Override
    public void run() {
        if (round.isDone()) round = recovery.sendPending(sessions.tokens()::contains);
    }
}
