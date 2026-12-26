package de.kalypzo.pansync.paper.storage;

import static de.kalypzo.pantheon.data.Condition.contains;
import static de.kalypzo.pantheon.data.Condition.eq;
import static de.kalypzo.pantheon.data.Condition.exists;
import static de.kalypzo.pantheon.data.Condition.lt;
import static de.kalypzo.pantheon.data.Condition.not;

import de.kalypzo.pansync.GiveResult;
import de.kalypzo.pantheon.data.Atomic;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.player.PlayerService;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;

/** The database: who owns a player, and saves that only the owner may write. Any thread. */
public final class Storage {

    private static final int HELD_PER_QUERY = 1000;

    private final PlayerService players;
    private final String node;
    private final SaveFiles files;
    private final Logger log;
    private final Executor later;
    private volatile boolean closed;

    /** @param later runs a task after the pause between two attempts */
    public Storage(PlayerService players, String node, SaveFiles files, Logger log, Executor later) {
        this.players = players;
        this.node = node;
        this.files = files;
        this.log = log;
        this.later = later;
    }

    /** Stops all repetitions; the next start takes over. */
    public void close() {
        closed = true;
    }

    public CompletableFuture<Optional<Doc>> load(UUID player) {
        return players.load(player);
    }

    public static boolean holds(Optional<Doc> doc, String token) {
        return doc.flatMap(d -> d.find(Fields.TOKEN)).filter(token::equals).isPresent();
    }

    /** Fails if there is no answer. The claim can have worked nevertheless, only a look at the token tells. */
    public CompletableFuture<Boolean> claim(UUID player, String token) {
        return players.data(player).atomic().require(Fields.HOLDER, not(exists())).set(Fields.HOLDER, node)
                .set(Fields.TOKEN, token).commit();
    }

    /** {@code false}: the token did not hold the player. */
    public CompletableFuture<Boolean> release(UUID player, String token) {
        return players.data(player).atomic().require(Fields.TOKEN, eq(token)).unset(Fields.HOLDER)
                .unset(Fields.TOKEN).commit();
    }

    /**
     * Releases a player nobody may save any more, again and again until that is certain.
     *
     * @param extraRounds how often to go on although the token does not hold the player: a claim without an answer can
     *                    still arrive
     */
    public void giveBack(UUID player, String token, int extraRounds) {
        release(player, token).whenComplete((released, error) -> {
            if (closed || error == null && (released || extraRounds == 0)) return;
            later.execute(() -> giveBack(player, token, error == null ? extraRounds - 1 : extraRounds));
        });
    }

    public CompletableFuture<GiveResult> give(UUID player, String key, String item) {
        return players.data(player).atomic().require(Fields.GIVEN, not(contains(key))).add(Fields.GIVEN, key)
                .add(Fields.QUEUE, new Gift(key, item).text()).commit()
                .thenApply(done -> done ? GiveResult.QUEUED : GiveResult.ALREADY_GIVEN);
    }

    /**
     * Writes a save. Fails if it is not known whether it arrived: then it lies in the folder "pending".
     *
     * @param changed the values to write, the others are in the database already
     */
    public CompletableFuture<SaveOutcome> save(Save save, Collection<String> changed) {
        return commit(save, changed).thenCompose(done -> done
                        ? CompletableFuture.completedFuture(SaveOutcome.SAVED)
                        : load(save.player()).thenApply(doc -> whyRefused(save, doc)))
                .whenComplete((outcome, error) -> {
                    if (error != null) {
                        files.writePending(save);
                        return;
                    }
                    if (outcome == SaveOutcome.LOST) {
                        Path file = files.writeLate(save);
                        log.error("Player {} no longer belonged to this server. The state was not saved, it lies in {}. Compare"
                                + " it with what the player has now before using it: after a long outage it can be in the"
                                + " database already.", save.player(), file);
                    }
                    files.deletePending(save, save.no());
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

    private static SaveOutcome whyRefused(Save save, Optional<Doc> doc) {
        if (doc.map(d -> d.get(Fields.RECENT)).orElse(List.of()).contains(save.id())) return SaveOutcome.SAVED;
        if (!holds(doc, save.token())) return SaveOutcome.LOST;
        if (doc.orElseThrow().get(Fields.SAVE_NO) >= save.no()) return SaveOutcome.SUPERSEDED;
        throw new IllegalStateException("Save " + save.no() + " was refused without a reason");
    }

    /** Before a stop: whatever happens to the answer, the state is safe. */
    public void keepAsFile(Save save) {
        files.writePending(save);
    }

    // ---------- for the recovery ----------

    /** Only speed, {@link #held} works without. */
    void indexHolders() {
        players.index(Fields.HOLDER);
    }

    /** Players who belong to this server according to the database, not necessarily all at once. */
    CompletableFuture<List<Doc>> held() {
        return players.query().where(Fields.HOLDER, eq(node)).limit(HELD_PER_QUERY).fetch();
    }

    boolean closed() {
        return closed;
    }

    /** Runs a task after the pause between two attempts. */
    void later(Runnable task) {
        later.execute(task);
    }

    public static Executor every(long millis) {
        return CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS);
    }
}
