/**
 * The plugin. {@code PanSyncRuntime} wires everything together, the work is done in the packages below:
 *
 * <ul>
 *   <li>{@code session}: a player on this server, from joining to leaving
 *   <li>{@code storage}: the database, and files for what it did not take
 *   <li>{@code item}: items as bytes and text, also those this server cannot read
 *   <li>{@code husksync}: the import from HuskSync, needed only once
 * </ul>
 *
 * <p>{@code session} uses {@code storage} and {@code item}, never the other way round. {@code husksync} uses all three, none of
 * them knows it.
 */
@NullMarked
package de.kalypzo.pansync.paper;

import org.jspecify.annotations.NullMarked;
