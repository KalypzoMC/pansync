package de.kalypzo.pansync.paper.husksync;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * One state of HuskSync in the form panSync stores.
 *
 * @param values what is missing here was missing in HuskSync too and stays as the player has it
 * @param notes  what an admin should know, for the report
 */
record HuskSyncState(Map<String, String> values, int items, int unreadable, int lockedMaps, List<String> notes) {

    private static final int FORMAT = 5;

    /** @param accept take items over although something of them gets lost */
    static HuskSyncState read(byte[] stored, ImportServer server, boolean accept) throws UnusableStateException {
        try {
            JsonObject root = JsonParser.parseString(new String(Snappy.decompress(stored), StandardCharsets.UTF_8)).getAsJsonObject();
            int format = root.get("format_version").getAsInt();
            if (format != FORMAT || !root.get("platform_type").getAsString().equals("bukkit")) {
                throw new UnusableStateException("Unbekanntes Format " + format);
            }
            return new HuskSyncReader(root.getAsJsonObject("data"), server).read(accept);
        } catch (UnusableStateException e) {
            throw e;
        } catch (Exception e) { // whatever is wrong with a damaged state, it only concerns this player
            throw new UnusableStateException("Der Stand ist beschädigt: " + e);
        }
    }
}
