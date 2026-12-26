package de.kalypzo.pansync.paper;

import static de.kalypzo.pantheon.language.Arg.arg;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import de.kalypzo.pansync.paper.storage.Fields;
import de.kalypzo.pansync.paper.storage.Storage;
import de.kalypzo.pantheon.data.Condition;
import de.kalypzo.pantheon.data.Doc;
import de.kalypzo.pantheon.data.PlayerFields;
import de.kalypzo.pantheon.language.Arg;
import de.kalypzo.pantheon.language.Language;
import de.kalypzo.pantheon.language.MessageKey;
import de.kalypzo.pantheon.player.PlayerService;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;

/** {@code /pansync release <player>}: takes a player away from a server that does not come back. */
record ReleaseCommand(PlayerService players, Storage storage, Language language) {

    LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("release").then(Commands.argument("player", StringArgumentType.word())
                .executes(context -> release(context, false))
                .then(Commands.literal("confirm").executes(context -> release(context, true))));
    }

    private int release(CommandContext<CommandSourceStack> context, boolean confirmed) {
        CommandSender sender = context.getSource().getSender();
        String player = StringArgumentType.getString(context, "player");
        find(player).thenCompose(found -> {
            String token = found.flatMap(doc -> doc.find(Fields.TOKEN)).orElse(null);
            if (token == null) return say(sender, PanSyncMessage.RELEASE_FREE, arg("player", player));
            String server = found.orElseThrow().get(Fields.HOLDER);
            if (!confirmed) {
                return say(sender, PanSyncMessage.RELEASE_CONFIRM, arg("player", player), arg("server", server));
            }
            return storage.release(UUID.fromString(found.orElseThrow().id()), token).thenCompose(done -> say(sender,
                    done ? PanSyncMessage.RELEASE_DONE : PanSyncMessage.RELEASE_CHANGED, arg("player", player), arg("server", server)));
        }).whenComplete((v, error) -> {
            if (error != null) say(sender, PanSyncMessage.RELEASE_NO_ANSWER, arg("reason", String.valueOf(error.getMessage())));
        });
        return Command.SINGLE_SUCCESS;
    }

    private CompletableFuture<Void> say(CommandSender sender, MessageKey message, Arg... args) {
        language.send(sender, message, args);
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
