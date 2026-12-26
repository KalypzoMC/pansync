package de.kalypzo.pansync.paper.item;

import java.util.List;

/**
 * An item as text.
 *
 * @param rest what one stack may not hold in storage
 */
public record EncodedItem(String data, List<StoredItem> rest) {}
