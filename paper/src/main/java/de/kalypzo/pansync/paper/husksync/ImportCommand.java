package de.kalypzo.pansync.paper.husksync;

import static de.kalypzo.pantheon.language.Arg.arg;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import de.kalypzo.pantheon.language.Language;
import de.kalypzo.pantheon.language.Message;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.slf4j.Logger;

/** {@code /pansync import check|run|skip|accept}, for the console. */
public record ImportCommand(HuskSyncImport job, Path config, Language language, Logger log,
                            AtomicBoolean running) {

    public LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("import").requires(source -> !(source.getSender() instanceof Player))
                .then(Commands.literal("check").executes(context -> start(context, false)))
                .then(Commands.literal("run").executes(context -> start(context, true)))
                .then(Commands.literal("skip").executes(this::skipAll)
                        .then(Commands.literal("confirm").executes(context -> settleWithoutImport()))
                        .then(player().executes(this::skipPlayer)))
                .then(Commands.literal("accept").then(player().executes(this::accept)));
    }

    /** By UUID, as the report names them. */
    private static RequiredArgumentBuilder<CommandSourceStack, UUID> player() {
        return Commands.argument("player", ArgumentTypes.uuid());
    }

    private int skipAll(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        language.send(sender, ImportMessage.CONFIRM_SKIP);
        if (Files.exists(config)) language.send(sender, ImportMessage.CONFIG_FOUND);
        return Command.SINGLE_SUCCESS;
    }

    private int settleWithoutImport() {
        answer(job.settle("skipped"), language.message(ImportMessage.SKIPPED),
                language.message(ImportMessage.ALREADY_SETTLED));
        return Command.SINGLE_SUCCESS;
    }

    private int skipPlayer(CommandContext<CommandSourceStack> context) {
        UUID player = context.getArgument("player", UUID.class);
        answer(job.skip(player), language.message(ImportMessage.PLAYER_SKIPPED).with("player", player.toString()),
                language.message(ImportMessage.PLAYER_NOT_FAILED).with("player", player.toString()));
        return Command.SINGLE_SUCCESS;
    }

    private int accept(CommandContext<CommandSourceStack> context) {
        UUID player = context.getArgument("player", UUID.class);
        job.accept(player);
        language.send(context.getSource().getSender(), ImportMessage.ACCEPTED, arg("player", player.toString()));
        return Command.SINGLE_SUCCESS;
    }

    /** Into the log: the answer comes later, and a remote console has hung up by then. */
    private void answer(CompletableFuture<Boolean> done, Message yes, Message no) {
        done.whenComplete((ok, error) -> {
            if (error != null) log.error("Die Datenbank antwortet nicht, nichts geändert", error);
            else log.info((ok ? yes : no).plain(language.defaultLocale()));
        });
    }

    private int start(CommandContext<CommandSourceStack> context, boolean write) {
        CommandSender sender = context.getSource().getSender();
        if (!running.compareAndSet(false, true)) {
            language.send(sender, ImportMessage.RUNNING);
            return 0;
        }
        language.send(sender, write ? ImportMessage.STARTED : ImportMessage.CHECK_STARTED);
        Thread.ofPlatform().name("panSync import").daemon().start(() -> {
            try {
                HuskSyncDatabase source = HuskSyncDatabase.from(config);
                log.info("Lese {}", source);
                job.run(source, write).forEach(log::info);
            } catch (Exception | LinkageError e) {
                log.error("Der Import ist abgebrochen und nicht erledigt. Ein neuer Lauf macht dort weiter", e);
            } finally {
                running.set(false);
            }
        });
        return Command.SINGLE_SUCCESS;
    }
}
