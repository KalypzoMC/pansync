package de.kalypzo.pansync.paper.storage;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One complete state of a player on its way into the database.
 *
 * @param no      higher than that of every earlier save of the player
 * @param recent  the ids of the last saves including this one
 * @param queue   gifts to add, for items that found no room
 * @param taken   gifts that are in the inventory now
 * @param release whether the player leaves this server with it
 */
public record Save(UUID player, String token, long no, String id, int dataVersion, Map<String, String> values,
            List<String> recent, List<String> queue, List<String> taken, boolean release) {}
