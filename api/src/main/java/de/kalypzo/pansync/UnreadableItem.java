package de.kalypzo.pansync;

/**
 * A stored item this server cannot read, for example because it uses a song only another server knows. panSync keeps it
 * and tries again on every load.
 *
 * @param slot   the slot it was in, in Bukkit's order
 * @param nbt    the content as text
 * @param data   the stored bytes, readable by {@code ItemStack.deserializeBytes} where everything it needs is known
 * @param reason why it cannot be read
 */
public record UnreadableItem(PlayerContainer container, int slot, String nbt, byte[] data, String reason) {}
