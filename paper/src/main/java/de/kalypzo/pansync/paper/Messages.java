package de.kalypzo.pansync.paper;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** What players see. shortcut: German only, move to Pantheon's language files once the network needs more. */
final class Messages {

    static final Component STARTING = Component.text("Der Server räumt noch auf. Bitte versuche es gleich noch einmal.");
    static final Component NO_PANTHEON = Component.text("Der Server kann gerade keine Spielerdaten laden. Bitte versuche es später noch einmal.");
    static final Component NOT_RELEASED = Component.text("Dein vorheriger Server hat deine Daten noch nicht gespeichert. Bitte versuche es gleich noch einmal.");
    static final Component NEWER_VERSION = Component.text("Deine Daten stammen von einer neueren Minecraft-Version als dieser Server.");
    static final Component LOAD_FAILED = Component.text("Deine Daten konnten nicht geladen werden. Sie sind unverändert gespeichert, bitte melde dich beim Team.");
    static final Component TAKEN_AWAY = Component.text("Deine Daten gehören inzwischen einem anderen Server. Bitte verbinde dich neu.");
    static final Component RESTART = Component.text("Der Server wird neu gestartet.");

    private Messages() {}

    static Component unreadable(int count) {
        return Component.text(count == 1
                ? "Ein Item kann dieser Server nicht anzeigen. Es bleibt sicher gespeichert."
                : count + " Items kann dieser Server nicht anzeigen. Sie bleiben sicher gespeichert.", NamedTextColor.YELLOW);
    }
}
