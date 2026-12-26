package de.kalypzo.pansync.paper.husksync;

import java.util.function.Consumer;

/** Where the states of HuskSync come from. */
interface HuskSyncSource {

    /** @return how many players HuskSync knows without a state */
    int read(Consumer<HuskSyncRow> each) throws Exception;
}
