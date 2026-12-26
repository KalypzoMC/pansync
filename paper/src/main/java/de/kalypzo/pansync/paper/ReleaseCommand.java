package de.kalypzo.pansync.paper;

import de.kalypzo.pantheon.data.Condition;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.PlayerFields;
import de.kalypzo.pantheon.player.PlayerService;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** {@code /pansync release <player>}: takes a player away from a server that does not come back. */
record ReleaseCommand(PlayerService players, Storage storage) implements CommandExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 2 || args.length > 3 || !args[0].equals("release")) return false;
        boolean confirmed = args.length == 3 && args[2].equals("confirm");
        find(args[1]).thenCompose(found -> {
            String token = found.flatMap(doc -> doc.find(Fields.TOKEN)).orElse(null);
            if (token == null) return say(sender, args[1] + " gehört gerade keinem Server.");
            String server = found.orElseThrow().get(Fields.HOLDER);
            if (!confirmed) {
                return say(sender, args[1] + " gehört dem Server " + server + ". Gib nur frei, wenn dieser Server nicht"
                        + " wiederkommt: Was der Spieler dort seit dem letzten Speichern getan hat, geht verloren oder"
                        + " kann doppelt sein. Bestätigen mit: /pansync release " + args[1] + " confirm");
            }
            return storage.release(UUID.fromString(found.orElseThrow().id()), token).thenCompose(done -> say(sender, done
                    ? args[1] + " ist frei, vorher bei " + server + "."
                    : args[1] + " hat inzwischen den Server gewechselt, nichts geändert."));
        }).whenComplete((v, error) -> {
            if (error != null) say(sender, "Die Datenbank antwortet nicht: " + error.getMessage());
        });
        return true;
    }

    private static CompletableFuture<Void> say(CommandSender sender, String text) {
        sender.sendMessage(text);
        return CompletableFuture.completedFuture(null);
    }

    private CompletableFuture<Optional<Doc>> find(String nameOrId) {
        try {
            return storage.load(UUID.fromString(nameOrId));
        } catch (IllegalArgumentException e) {
            return players.query().where(PlayerFields.NAME, Condition.eq(nameOrId)).first();
        }
    }
}
