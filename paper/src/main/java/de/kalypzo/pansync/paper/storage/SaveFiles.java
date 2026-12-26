package de.kalypzo.pansync.paper.storage;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Saves as files. "pending": not certainly in the database, sent again. "late": the database refused it because the
 * player belonged to somebody else, an admin has to look at it. Any thread.
 */
public final class SaveFiles {

    private static final Gson GSON = new Gson();

    private final Path pending;
    private final Path late;
    private final Logger log;

    public SaveFiles(Path folder, Logger log) {
        this.pending = folder.resolve("pending");
        this.late = folder.resolve("late");
        this.log = log;
        try {
            Files.createDirectories(pending);
            Files.createDirectories(late);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---------- write ----------

    synchronized void writePending(Save save) {
        if (write(pending, save)) deletePending(save, save.no() - 1); // this one contains everything the older had
    }

    /** @return where it lies */
    synchronized Path writeLate(Save save) {
        write(late, save);
        return late.resolve(name(save));
    }

    private boolean write(Path folder, Save save) {
        try {
            Path part = folder.resolve(name(save) + ".part");
            Files.writeString(part, GSON.toJson(save));
            Files.move(part, folder.resolve(name(save)), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            log.error("Could not write a save of {} to {}", save.player(), folder, e);
            return false;
        }
    }

    /** Deletes the files of this session up to the given number. */
    synchronized void deletePending(Save save, long upTo) {
        for (Path file : pending()) {
            String name = file.getFileName().toString();
            if (!name.startsWith(prefix(save))) continue;
            long no = Long.parseLong(name.substring(prefix(save).length(), name.length() - ".json".length()));
            try {
                if (no <= upTo) Files.deleteIfExists(file);
            } catch (IOException e) {
                log.warn("Could not delete {}", file, e); // repeated and recognised later
            }
        }
    }

    // ---------- read ----------

    List<Path> pending() {
        try (Stream<Path> files = Files.list(pending)) {
            return files.filter(f -> f.toString().endsWith(".json")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The tokens of the sessions that left something behind. */
    Set<String> pendingTokens() {
        Set<String> tokens = new HashSet<>();
        for (Path file : pending()) {
            String[] name = file.getFileName().toString().split("_");
            if (name.length == 3) tokens.add(name[1]);
        }
        return tokens;
    }

    /** {@code null}: confirmed meanwhile, or unreadable. */
    @Nullable Save read(Path file) {
        try {
            Save save = GSON.fromJson(Files.readString(file), Save.class);
            if (save == null || save.token() == null) throw new JsonParseException("empty");
            return save;
        } catch (NoSuchFileException e) {
            return null;
        } catch (IOException | JsonParseException e) {
            log.error("Unreadable save {}, it is kept as .broken", file, e);
            file.toFile().renameTo(new File(file + ".broken"));
            return null;
        }
    }

    // ---------- names: player_token_number.json ----------

    private static String prefix(Save save) {
        return save.player() + "_" + save.token() + "_";
    }

    private static String name(Save save) {
        return prefix(save) + save.no() + ".json";
    }
}
