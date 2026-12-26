package de.kalypzo.pansync.paper.storage;

/**
 * A gift as it waits in the database.
 *
 * @param key  without spaces, the same key is given only once
 * @param item in Base64
 */
public record Gift(String key, String item) {

    public static Gift parse(String text) {
        int space = text.indexOf(' ');
        return new Gift(text.substring(0, space), text.substring(space + 1));
    }

    public String text() {
        return key + " " + item;
    }
}
