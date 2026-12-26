package de.kalypzo.pansync.paper;

import static de.kalypzo.pantheon.data.Condition.contains;
import static de.kalypzo.pantheon.data.Condition.eq;
import static de.kalypzo.pantheon.data.Condition.exists;
import static de.kalypzo.pantheon.data.Condition.lt;
import static de.kalypzo.pantheon.data.Condition.not;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import de.kalypzo.pansync.GiveResult;
import de.kalypzo.pantheon.data.Atomic;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.player.PlayerService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** Who owns a player, and getting saves into the database even if it is away for a while. Any thread. */
final class Storage {

    enum Outcome {
        SAVED,
        /** Refused, because a newer save of the same session was faster. */
        SUPERSEDED,
        /** The player no longer belonged to this server. The state is in the folder "late". */
        LOST
    }

    private static final Gson GSON = new Gson();
    private static final int HELD_PER_QUERY = 1000;

    private final PlayerService players;
    private final String node;
    private final Path pending;
    private final Path late;
    private final Logger log;
    private final Executor later;
    private volatile boolean closed;
    /** Sessions of the run before. No newer save of them can be on its way. */
    private final Set<String> lastRun = ConcurrentHashMap.newKeySet();
    /** Sessions whose save failed and was reported. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    /** @param later runs a task after the pause between two attempts */
    Storage(PlayerService players, String node, Path folder, Logger log, Executor later) {
        this.players = players;
        this.node = node;
        this.pending = folder.resolve("pending");
        this.late = folder.resolve("late");
        this.log = log;
        this.later = later;
        try {
            Files.createDirectories(pending);
            Files.createDirectories(late);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Stops all repetitions; the next start takes over. */
    void close() {
        closed = true;
    }

    CompletableFuture<Optional<Doc>> load(UUID player) {
        return players.load(player);
    }

    static boolean holds(Optional<Doc> doc, String token) {
        return doc.flatMap(d -> d.find(Fields.TOKEN)).filter(token::equals).isPresent();
    }

    /** Fails if there is no answer. The claim can have worked nevertheless, only a look at the token tells. */
    CompletableFuture<Boolean> claim(UUID player, String token) {
        return players.data(player).atomic().require(Fields.HOLDER, not(exists())).set(Fields.HOLDER, node)
                .set(Fields.TOKEN, token).commit();
    }

    /** {@code false}: the token did not hold the player. */
    CompletableFuture<Boolean> release(UUID player, String token) {
        return players.data(player).atomic().require(Fields.TOKEN, eq(token)).unset(Fields.HOLDER)
                .unset(Fields.TOKEN).commit();
    }

    /**
     * Releases a player nobody may save any more, again and again until that is certain.
     *
     * @param extraRounds how often to go on although the token does not hold the player: a claim without an answer can
     *                    still arrive
     */
    void giveBack(UUID player, String token, int extraRounds) {
        release(player, token).whenComplete((released, error) -> {
            if (closed || error == null && (released || extraRounds == 0)) return;
            later.execute(() -> giveBack(player, token, error == null ? extraRounds - 1 : extraRounds));
        });
    }

    CompletableFuture<GiveResult> give(UUID player, String key, String item) {
        return players.data(player).atomic().require(Fields.GIVEN, not(contains(key))).add(Fields.GIVEN, key)
                .add(Fields.QUEUE, key + " " + item).commit()
                .thenApply(done -> done ? GiveResult.QUEUED : GiveResult.ALREADY_GIVEN);
    }

    /**
     * Writes a save. Fails if it is not known whether it arrived: then it lies in the folder "pending".
     *
     * @param changed the values to write, the others are in the database already
     */
    CompletableFuture<Outcome> save(Save save, Collection<String> changed) {
        return commit(save, changed).thenCompose(done -> done
                        ? CompletableFuture.completedFuture(Outcome.SAVED)
                        : load(save.player()).thenApply(doc -> whyRefused(save, doc)))
                .whenComplete((outcome, error) -> {
                    if (error != null) {
                        write(pending, save);
                        return;
                    }
                    if (outcome == Outcome.LOST) {
                        write(late, save);
                        log.severe("Player " + save.player() + " no longer belonged to this server. The state was not"
                                + " saved, it lies in " + late.resolve(name(save)) + ". Compare it with what the player has"
                                + " now before using it: after a long outage it can be in the database already.");
                    }
                    forget(save, save.no());
                });
    }

    private CompletableFuture<Boolean> commit(Save save, Collection<String> changed) {
        Atomic atomic = players.data(save.player()).atomic().require(Fields.TOKEN, eq(save.token()))
                .require(Fields.SAVE_NO, lt(save.no())).set(Fields.SAVE_NO, save.no())
                .set(Fields.RECENT, save.recent()).set(Fields.DATA_VERSION, save.dataVersion());
        for (String name : changed) atomic.set(Fields.VALUES.get(name), save.values().get(name));
        for (String gift : save.taken()) atomic.remove(Fields.QUEUE, gift);
        for (String gift : save.queue()) atomic.add(Fields.QUEUE, gift);
        if (save.release()) atomic.unset(Fields.HOLDER).unset(Fields.TOKEN);
        return atomic.commit();
    }

    private static Outcome whyRefused(Save save, Optional<Doc> doc) {
        if (doc.map(d -> d.get(Fields.RECENT)).orElse(List.of()).contains(save.id())) return Outcome.SAVED;
        if (!holds(doc, save.token())) return Outcome.LOST;
        if (doc.orElseThrow().get(Fields.SAVE_NO) >= save.no()) return Outcome.SUPERSEDED;
        throw new IllegalStateException("Save " + save.no() + " was refused without a reason");
    }

    // ---------- files ----------

    /** Before a stop: whatever happens to the answer, the state is safe. */
    void keep(Save save) {
        write(pending, save);
    }

    private static String prefix(Save save) {
        return save.player() + "_" + save.token() + "_";
    }

    private static String name(Save save) {
        return prefix(save) + save.no() + ".json";
    }

    private synchronized void write(Path folder, Save save) {
        try {
            Path part = folder.resolve(name(save) + ".part");
            Files.writeString(part, GSON.toJson(save));
            Files.move(part, folder.resolve(name(save)), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.log(Level.SEVERE, "Could not write a save of " + save.player() + " to " + folder, e);
            return;
        }
        if (folder.equals(pending)) forget(save, save.no() - 1); // this one contains everything the older had
    }

    /** Deletes the files of this session up to the given number. */
    private synchronized void forget(Save save, long upTo) {
        for (Path file : files()) {
            String name = file.getFileName().toString();
            if (!name.startsWith(prefix(save))) continue;
            long no = Long.parseLong(name.substring(prefix(save).length(), name.length() - ".json".length()));
            try {
                if (no <= upTo) Files.deleteIfExists(file);
            } catch (IOException e) {
                log.log(Level.WARNING, "Could not delete " + file, e); // repeated and recognised later
            }
        }
    }

    private List<Path> files() {
        try (Stream<Path> files = Files.list(pending)) {
            return files.filter(f -> f.toString().endsWith(".json")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Sends the waiting saves of all sessions that are over. @return the tokens of those that have to wait longer */
    CompletableFuture<Set<String>> sendPending(Predicate<String> active) {
        Set<String> stuck = ConcurrentHashMap.newKeySet();
        List<CompletableFuture<?>> sent = new ArrayList<>();
        for (Path file : files()) {
            Save save;
            try {
                save = GSON.fromJson(Files.readString(file), Save.class);
                if (save == null || save.token() == null) throw new JsonParseException("empty");
            } catch (java.nio.file.NoSuchFileException e) {
                continue; // confirmed meanwhile
            } catch (IOException | JsonParseException e) {
                log.log(Level.SEVERE, "Unreadable save " + file + ", it is kept as .broken", e);
                file.toFile().renameTo(new java.io.File(file + ".broken"));
                continue;
            }
            if (active.test(save.token())) continue;
            sent.add(step(() -> save(save, Fields.VALUES.keySet().stream().filter(save.values()::containsKey).toList()))
                    .handle((outcome, error) -> {
                        if (error == null) {
                            log.info("Caught up on a save of " + save.player() + ": " + outcome);
                            if (lastRun.contains(save.token()) && !save.release()) giveBack(save.player(), save.token(), 0);
                            return null;
                        }
                        stuck.add(save.token());
                        if (reported.add(save.token())) {
                            log.warning("Player " + save.player() + " cannot play anywhere until " + file
                                    + " is in the database. It is sent again and again: " + error);
                        }
                        return null;
                    }));
        }
        return CompletableFuture.allOf(sent.toArray(CompletableFuture[]::new)).thenApply(v -> stuck);
    }

    // ---------- start ----------

    /**
     * Catches up on what the last run left behind: first its saves, then its players. Completes once only players are
     * left whose save the database does not take.
     */
    CompletableFuture<Void> recover() {
        CompletableFuture<Void> done = new CompletableFuture<>();
        for (Path file : files()) {
            String[] name = file.getFileName().toString().split("_");
            if (name.length == 3) lastRun.add(name[1]);
        }
        players.index(Fields.HOLDER); // only speed, the query works without
        recover(done, 0);
        return done;
    }

    private void recover(CompletableFuture<Void> done, int round) {
        if (closed) return;
        step(() -> sendPending(token -> false).thenCompose(this::releaseHeld)).whenComplete((left, error) -> {
            if (error == null && !left) {
                done.complete(null);
                return;
            }
            if (error != null && round % 30 == 0) {
                log.warning("Cannot let anybody in yet, the last run is not cleared up: " + error);
            }
            later.execute(() -> recover(done, round + 1));
        });
    }

    private static <T> CompletableFuture<T> step(Supplier<CompletableFuture<T>> step) {
        try {
            return step.get();
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    /** {@code true} if there were any, so that it looks again. */
    private CompletableFuture<Boolean> releaseHeld(Set<String> stuck) {
        return players.query().where(Fields.HOLDER, eq(node)).limit(HELD_PER_QUERY).fetch().thenCompose(held -> {
            List<CompletableFuture<Boolean>> released = new ArrayList<>();
            for (Doc doc : held) {
                doc.find(Fields.TOKEN).filter(token -> !stuck.contains(token))
                        .ifPresent(token -> released.add(release(UUID.fromString(doc.id()), token)));
            }
            if (!released.isEmpty()) log.info("Releasing " + released.size() + " players the last run still held");
            return CompletableFuture.allOf(released.toArray(CompletableFuture[]::new)).thenApply(v -> !released.isEmpty());
        });
    }

    static Executor every(long millis) {
        return CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS);
    }
}
