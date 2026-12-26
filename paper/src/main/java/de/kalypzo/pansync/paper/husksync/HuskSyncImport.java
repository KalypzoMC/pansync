package de.kalypzo.pansync.paper.husksync;

import static de.kalypzo.pantheon.data.Condition.contains;
import static de.kalypzo.pantheon.data.Condition.exists;
import static de.kalypzo.pantheon.data.Condition.not;

import de.kalypzo.pansync.paper.item.ItemCodec;
import de.kalypzo.pansync.paper.item.ItemNbt;
import de.kalypzo.pansync.paper.session.PlayerValues;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pantheon.data.Atomic;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.Store;
import de.kalypzo.pantheon.player.PlayerService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import org.jspecify.annotations.Nullable;

/** Takes the players over from HuskSync, and remembers for the whole network that this is settled. Any thread. */
public final class HuskSyncImport {

    private enum Written { IMPORTED, PRESENT, HELD }

    private static final String DOC = "import";
    private static final String SNAPSHOT = "husksync:";
    private static final int ATTEMPTS = 3;
    /** Attributes are missing: only a server knows its defaults. */
    private static final Map<String, String> NOTHING = Map.of(Fields.INVENTORY, "", Fields.ENDER_CHEST, "", Fields.UNREADABLE, "",
            Fields.HEALTH, PlayerValues.FULL, Fields.HUNGER, "20;5.0;0.0", Fields.XP, "0;0.0;0", Fields.EFFECTS, "[]", Fields.PDC, emptyPdc());

    private final PlayerService players;
    private final Store store;
    private final ImportServer server;
    private final int version;
    private final Path folder;
    /** Players whose losses an admin has seen. */
    private final Set<UUID> accepted = ConcurrentHashMap.newKeySet();

    public HuskSyncImport(PlayerService players, Store store, ImportServer server, int version, Path folder) {
        this.players = players;
        this.store = store;
        this.server = server;
        this.version = version;
        this.folder = folder;
    }

    private static String emptyPdc() {
        try {
            return ItemCodec.encode(ItemNbt.plainBytes(CompoundBinaryTag.empty()));
        } catch (IOException e) {
            throw new IllegalStateException(e); // memory only
        }
    }

    /** Whether players may join anywhere: imported, or skipped on purpose. */
    public CompletableFuture<Boolean> settled() {
        return store.load(DOC).thenApply(doc -> doc.flatMap(d -> d.find(Fields.IMPORT)).isPresent());
    }

    /** Opens the whole network. Conditional, so Pantheon never replays it later. */
    CompletableFuture<Boolean> settle(String how) {
        return store.create(DOC, doc -> doc.set(Fields.IMPORT, how));
    }

    void accept(UUID player) {
        accepted.add(player);
    }

    /**
     * Lets a player whose state is broken start with nothing. Without a stored state it would be what the server the
     * player happens to join has kept from long ago, and those items exist elsewhere by now.
     *
     * @return {@code false} if there is nothing to skip
     */
    CompletableFuture<Boolean> skip(UUID player) {
        Atomic atomic = players.data(player).atomic().require(Fields.IMPORT_ERROR, exists())
                .require(Fields.DATA_VERSION, not(exists())).unset(Fields.IMPORT_ERROR).set(Fields.DATA_VERSION, version);
        NOTHING.forEach((name, value) -> atomic.set(Fields.VALUES.get(name), value));
        return atomic.commit();
    }

    /**
     * Reads every player and, if {@code write}, stores those who have nothing yet. Blocks.
     *
     * @return the sums, the details are in the report
     */
    List<String> run(HuskSyncSource source, boolean write) throws Exception {
        int[] sums = new int[7]; // taken over, present, failed, items, unreadable, locked maps, held
        List<String> report = new ArrayList<>();
        int without = source.read(row -> {
            String who = row.name() + " (" + row.player() + "): ";
            HuskSyncState state = null;
            String error = null;
            try {
                state = HuskSyncState.read(row.data(), server, accepted.contains(row.player()));
            } catch (UnusableStateException e) {
                error = e.getMessage();
            }
            Written written;
            try {
                written = write ? write(row, state, error) : Written.IMPORTED;
            } catch (CompletionException e) {
                throw new IllegalStateException(who + "nicht geschrieben", e); // an admin has to know at whom it stops
            }
            if (written == Written.PRESENT) {
                sums[1]++;
                report.add("UNVERÄNDERT " + who + "hat schon in panSync gespielt oder ist schon importiert");
            } else if (written == Written.HELD) {
                sums[6]++;
                report.add("NICHT IMPORTIERT " + who + "ist gerade auf einem Server");
            } else if (error != null) {
                sums[2]++;
                report.add("FEHLGESCHLAGEN " + who + error);
            } else {
                sums[0]++;
                sums[3] += state.items();
                sums[4] += state.unreadable();
                sums[5] += state.lockedMaps();
                for (String note : state.notes()) report.add(who + note);
            }
        });
        List<String> out = new ArrayList<>(List.of(
                (write ? "Importiert: " : "Lesbar: ") + sums[0] + " Spieler mit " + sums[3] + " Items",
                "Fehlgeschlagen: " + sums[2] + (sums[2] == 0 ? "" : ", diese Spieler kommen nicht herein"),
                "Ohne Stand in HuskSync, gelten als neu: " + without,
                "Hier unlesbare Items, bleiben gespeichert: " + sums[4],
                "Gesperrte Karten, ihre Bilder werden noch nicht übernommen: " + sums[5]));
        if (write) out.add("Hatten schon einen Stand in panSync, unverändert: " + sums[1]);
        if (sums[6] > 0) out.add("Gerade auf einem Server, nicht importiert: " + sums[6]);
        out.add("Einzelheiten: " + report(write ? "import-run.txt" : "import-check.txt", out, report));
        // Only now: whoever fails before this line runs it again
        if (write && sums[0] + sums[1] == 0) {
            out.add("Der Import ist NICHT erledigt: Kein einziger Spieler wurde übernommen. Ist das die richtige Datenbank?"
                    + " Ohne HuskSync: /pansync import skip");
        } else if (write && sums[6] == 0) {
            settle("imported").join();
            out.add("Der Import ist erledigt, alle Server öffnen.");
        } else if (write) {
            out.add("Der Import ist NICHT erledigt. Alle Server leeren und noch einmal starten."
                    + " Hält ein abgeschalteter Server die Spieler: /pansync release <Spieler>");
        }
        return out;
    }

    private Path report(String name, List<String> sums, List<String> lines) throws IOException {
        List<String> all = new ArrayList<>(sums);
        all.add("");
        all.addAll(lines);
        return Files.write(folder.resolve(name), all);
    }

    /**
     * Only if nothing is stored yet, or an older state of HuskSync nobody has played with. Fails if the database does not
     * answer.
     */
    private Written write(HuskSyncRow row, @Nullable HuskSyncState state, @Nullable String error) {
        String id = SNAPSHOT + row.snapshot();
        for (int attempt = 1; ; attempt++) {
            try {
                if (commit(row, state, error, id, null)) return Written.IMPORTED;
                Doc doc = players.load(row.player()).join().orElseThrow();
                if (doc.get(Fields.DATA_VERSION) == 0) return Written.HELD;
                List<String> recent = doc.get(Fields.RECENT);
                // After a lost answer it can be our own
                if (recent.equals(List.of(id))) return attempt > 1 ? Written.IMPORTED : Written.PRESENT;
                boolean untouched = recent.size() == 1 && recent.getFirst().startsWith(SNAPSHOT);
                return untouched && commit(row, state, error, id, recent.getFirst()) ? Written.IMPORTED : Written.PRESENT;
            } catch (CompletionException e) {
                if (attempt == ATTEMPTS) throw e;
            }
        }
    }

    /** @param older the import to replace, {@code null} if there must be none */
    private boolean commit(HuskSyncRow row, @Nullable HuskSyncState state, @Nullable String error, String id, @Nullable String older) {
        Atomic atomic = players.data(row.player()).atomic().require(Fields.HOLDER, not(exists()));
        if (older == null) atomic.require(Fields.DATA_VERSION, not(exists()));
        else atomic.require(Fields.RECENT, contains(older)).require(Fields.SAVE_NO, not(exists()));
        if (state == null) {
            atomic.unset(Fields.DATA_VERSION).unset(Fields.RECENT).set(Fields.IMPORT_ERROR, String.valueOf(error));
        } else {
            atomic.unset(Fields.IMPORT_ERROR).set(Fields.DATA_VERSION, version).set(Fields.RECENT, List.of(id));
            Fields.VALUES.forEach((name, field) -> {
                String value = state.values().get(name);
                if (value == null) atomic.unset(field);
                else atomic.set(field, value);
            });
        }
        return atomic.commit().join();
    }
}
