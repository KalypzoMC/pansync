package de.kalypzo.pansync.paper.husksync;

import java.util.UUID;

/** The newest state of a player in HuskSync. */
record HuskSyncRow(UUID player, String name, UUID snapshot, byte[] data) {}
