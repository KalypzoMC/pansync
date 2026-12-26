package de.kalypzo.pansync.paper.storage;

import static de.kalypzo.pansync.paper.storage.FakePlayers.Trouble.ANSWER_LOST;
import static de.kalypzo.pansync.paper.storage.FakePlayers.Trouble.NONE;
import static de.kalypzo.pansync.paper.storage.FakePlayers.Trouble.OFFLINE;
import static org.assertj.core.api.Assertions.assertThat;

import de.kalypzo.pansync.GiveResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class StorageTest {

    private static final Logger LOG = LoggerFactory.getLogger("test");
    private static final UUID PLAYER = UUID.randomUUID();

    @TempDir
    Path folder;
    private final FakePlayers database = new FakePlayers();
    private final Queue<Runnable> later = new ArrayDeque<>();
    private Storage a;
    private Storage b;

    @BeforeEach
    void servers() {
        a = storage("a");
        b = storage("b");
    }

    private Storage storage(String node) {
        return new Storage(database.service, node, saveFiles(node), LOG, later::add);
    }

    private SaveFiles saveFiles(String node) {
        return new SaveFiles(folder.resolve(node), LOG);
    }

    private Recovery recovery(Storage storage) {
        return new Recovery(storage, saveFiles("a"), LOG);
    }

    private static Save save(String token, long no, String inventory, boolean release) {
        String id = token + no;
        return new Save(PLAYER, token, no, id, 1, Map.of(Fields.INVENTORY, inventory), List.of(id), List.of(), List.of(), release);
    }

    private static CompletableFuture<SaveOutcome> send(Storage storage, Save save) {
        return storage.save(save, Set.of(Fields.INVENTORY));
    }

    private Object inventory() {
        return database.of(PLAYER).get(Fields.VALUES.get(Fields.INVENTORY));
    }

    private Object holder() {
        return database.of(PLAYER).get(Fields.HOLDER);
    }

    private List<String> files(String path) throws IOException {
        try (Stream<Path> files = Files.list(folder.resolve(path))) {
            return files.map(f -> f.getFileName().toString()).toList();
        }
    }

    @Test
    void onlyOneServerOwnsThePlayer() {
        assertThat(a.claim(PLAYER, "ta").join()).isTrue();
        assertThat(b.claim(PLAYER, "tb").join()).isFalse();
        assertThat(send(a, save("ta", 1, "new", true)).join()).isEqualTo(SaveOutcome.SAVED);
        assertThat(b.claim(PLAYER, "tb").join()).isTrue();
        assertThat(holder()).isEqualTo("b");
    }

    @Test
    void anOlderSaveNeverReplacesANewerOne() throws IOException {
        a.claim(PLAYER, "ta");
        send(a, save("ta", 2, "newer", false));
        assertThat(send(a, save("ta", 1, "older", false)).join()).isEqualTo(SaveOutcome.SUPERSEDED);
        assertThat(inventory()).isEqualTo("newer");
        assertThat(files("a/late")).isEmpty();
    }

    @Test
    void aSaveThatDidNotArriveIsCaughtUpOn() throws IOException {
        a.claim(PLAYER, "ta");
        database.trouble.add(OFFLINE);
        assertThat(send(a, save("ta", 1, "state", true))).isCompletedExceptionally();
        assertThat(files("a/pending")).hasSize(1);
        assertThat(b.claim(PLAYER, "tb").join()).as("nobody gets the old state").isFalse();

        recovery(a).sendPending(token -> true).join();
        assertThat(inventory()).as("sessions that still run send themselves").isNull();
        recovery(a).sendPending(token -> false).join();
        assertThat(inventory()).isEqualTo("state");
        assertThat(holder()).isNull();
        assertThat(files("a/pending")).isEmpty();
    }

    @Test
    void aSaveWhoseAnswerGotLostIsRecognised() throws IOException {
        a.claim(PLAYER, "ta");
        database.trouble.add(ANSWER_LOST);
        assertThat(send(a, save("ta", 1, "state", true))).isCompletedExceptionally();
        b.claim(PLAYER, "tb");
        Save next = new Save(PLAYER, "tb", 2, "tb2", 1, Map.of(Fields.INVENTORY, "newer"), List.of("ta1", "tb2"),
                List.of(), List.of(), false);
        assertThat(send(b, next).join()).isEqualTo(SaveOutcome.SAVED);

        recovery(a).sendPending(token -> false).join();
        assertThat(inventory()).isEqualTo("newer");
        assertThat(files("a/pending")).isEmpty();
        assertThat(files("a/late")).isEmpty();
    }

    @Test
    void afterAnAdminReleaseTheLateSaveIsKeptAsAFile() throws IOException {
        a.claim(PLAYER, "ta");
        database.trouble.add(OFFLINE);
        send(a, save("ta", 1, "late", true));
        b.release(PLAYER, "ta").join();
        b.claim(PLAYER, "tb");
        send(b, save("tb", 5, "newer", false));

        recovery(a).sendPending(token -> false).join();
        assertThat(inventory()).isEqualTo("newer");
        assertThat(files("a/pending")).isEmpty();
        assertThat(files("a/late")).hasSize(1);
        assertThat(Files.readString(folder.resolve("a/late").resolve(files("a/late").getFirst()))).contains("late");
    }

    @Test
    void theNextStartSendsFilesFirstAndThenReleasesEverybody() throws IOException {
        UUID other = UUID.randomUUID();
        a.claim(PLAYER, "ta");
        a.claim(other, "to");
        a.keepAsFile(save("ta", 1, "at the stop", true));
        Recovery restarted = recovery(storage("a"));
        database.trouble.addAll(List.of(OFFLINE, NONE, OFFLINE)); // the file, then the query
        CompletableFuture<Void> done = restarted.recover();
        while (!later.isEmpty()) {
            assertThat(done).isNotDone();
            later.remove().run();
        }
        assertThat(done).isCompleted();
        assertThat(inventory()).isEqualTo("at the stop");
        assertThat(holder()).isNull();
        assertThat(database.of(other)).doesNotContainKey(Fields.HOLDER);
        assertThat(files("a/pending")).isEmpty();
    }

    @Test
    void oneSaveThatNeverArrivesOnlyKeepsItsOwnPlayerOut() throws IOException {
        UUID other = UUID.randomUUID();
        a.claim(PLAYER, "ta");
        a.claim(other, "to");
        a.keepAsFile(save("ta", 1, "too big", false));
        database.tooBig.add(PLAYER);
        Recovery restarted = recovery(storage("a"));
        CompletableFuture<Void> done = restarted.recover();
        for (int i = 0; i < 5 && !later.isEmpty(); i++) later.remove().run();
        assertThat(done).isCompleted();
        assertThat(database.of(other)).doesNotContainKey(Fields.HOLDER);
        assertThat(holder()).as("nobody gets the old state").isEqualTo("a");
        assertThat(files("a/pending")).hasSize(1);

        database.tooBig.clear();
        restarted.sendPending(token -> false).join();
        assertThat(inventory()).isEqualTo("too big");
        assertThat(holder()).as("released as well, although the save itself did not say so").isNull();
    }

    @Test
    void aBrokenFileDoesNotStopTheStart() throws IOException {
        Files.writeString(folder.resolve("a/pending/x.json"), "{");
        assertThat(recovery(a).recover()).isCompleted();
        assertThat(files("a/pending")).containsExactly("x.json.broken");
    }

    @Test
    void aNewerFileReplacesTheOlderOneOfTheSession() throws IOException {
        a.keepAsFile(save("ta", 1, "x", false));
        a.keepAsFile(save("ta", 2, "y", false));
        assertThat(files("a/pending")).containsExactly(PLAYER + "_ta_2.json");
    }

    @Test
    void aClaimThatArrivesLateIsStillGivenBack() {
        a.giveBack(PLAYER, "ta", 2); // nothing there yet
        a.claim(PLAYER, "ta");
        later.remove().run();
        assertThat(holder()).isNull();
        assertThat(later).isEmpty();
    }

    @Test
    void theSameKeyGivesOnlyOnce() {
        database.trouble.add(ANSWER_LOST);
        assertThat(a.give(PLAYER, "k", "item")).isCompletedExceptionally();
        assertThat(b.give(PLAYER, "k", "item").join()).isEqualTo(GiveResult.ALREADY_GIVEN);
        assertThat(database.of(PLAYER).get(Fields.QUEUE)).isEqualTo(List.of("k item"));
    }

    @Test
    void aGiftLeavesTheQueueTogetherWithTheInventoryThatContainsIt() {
        a.claim(PLAYER, "ta");
        a.give(PLAYER, "k", "item");
        Save save = new Save(PLAYER, "ta", 1, "id", 1, Map.of(Fields.INVENTORY, "with item"), List.of("id"),
                List.of("left over"), List.of("k item"), true);
        send(a, save).join();
        assertThat(database.of(PLAYER).get(Fields.QUEUE)).isEqualTo(List.of("left over"));
        assertThat(inventory()).isEqualTo("with item");
    }
}
