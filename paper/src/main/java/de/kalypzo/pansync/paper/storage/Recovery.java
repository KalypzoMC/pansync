package de.kalypzo.pansync.paper.storage;

import de.kalypzo.pantheon.data.Doc;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;

/** Catches up on what did not reach the database: after a start, and while the server runs. Any thread. */
public final class Recovery {

    private final Storage storage;
    private final SaveFiles files;
    private final Logger log;
    /** Sessions of the run before. No newer save of them can be on its way. */
    private final Set<String> lastRun = ConcurrentHashMap.newKeySet();
    /** Sessions whose save failed and was reported. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    public Recovery(Storage storage, SaveFiles files, Logger log) {
        this.storage = storage;
        this.files = files;
        this.log = log;
    }

    // ---------- start ----------

    /**
     * Catches up on what the last run left behind: first its saves, then its players. Completes once only players are
     * left whose save the database does not take.
     */
    public CompletableFuture<Void> recover() {
        CompletableFuture<Void> done = new CompletableFuture<>();
        lastRun.addAll(files.pendingTokens());
        storage.indexHolders();
        recover(done, 0);
        return done;
    }

    private void recover(CompletableFuture<Void> done, int round) {
        if (storage.closed()) return;
        step(() -> sendPending(token -> false).thenCompose(this::releaseHeld)).whenComplete((left, error) -> {
            if (error == null && !left) {
                done.complete(null);
                return;
            }
            if (error != null && round % 30 == 0) {
                log.warn("Cannot let anybody in yet, the last run is not cleared up: {}", error.toString());
            }
            storage.later(() -> recover(done, round + 1));
        });
    }

    /** {@code true} if there were any, so that it looks again. */
    private CompletableFuture<Boolean> releaseHeld(Set<String> stuck) {
        return storage.held().thenCompose(held -> {
            List<CompletableFuture<Boolean>> released = new ArrayList<>();
            for (Doc doc : held) {
                doc.find(Fields.TOKEN).filter(token -> !stuck.contains(token))
                        .ifPresent(token -> released.add(storage.release(UUID.fromString(doc.id()), token)));
            }
            if (!released.isEmpty()) log.info("Releasing {} players the last run still held", released.size());
            return CompletableFuture.allOf(released.toArray(CompletableFuture[]::new)).thenApply(v -> !released.isEmpty());
        });
    }

    // ---------- waiting saves ----------

    /** Sends the waiting saves of all sessions that are over. @return the tokens of those that have to wait longer */
    public CompletableFuture<Set<String>> sendPending(Predicate<String> active) {
        Set<String> stuck = ConcurrentHashMap.newKeySet();
        List<CompletableFuture<?>> sent = new ArrayList<>();
        for (Path file : files.pending()) {
            Save save = files.read(file);
            if (save == null || active.test(save.token())) continue;
            sent.add(step(() -> storage.save(save, Fields.VALUES.keySet().stream().filter(save.values()::containsKey).toList()))
                    .handle((outcome, error) -> {
                        if (error == null) {
                            log.info("Caught up on a save of {}: {}", save.player(), outcome);
                            if (lastRun.contains(save.token()) && !save.release()) storage.giveBack(save.player(), save.token(), 0);
                            return null;
                        }
                        stuck.add(save.token());
                        if (reported.add(save.token())) {
                            log.warn("Player {} cannot play anywhere until {} is in the database. It is sent again and again: {}",
                                    save.player(), file, error.toString());
                        }
                        return null;
                    }));
        }
        return CompletableFuture.allOf(sent.toArray(CompletableFuture[]::new)).thenApply(v -> stuck);
    }

    private static <T> CompletableFuture<T> step(Supplier<CompletableFuture<T>> step) {
        try {
            return step.get();
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }
}
