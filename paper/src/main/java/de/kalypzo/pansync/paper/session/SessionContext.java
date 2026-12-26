package de.kalypzo.pansync.paper.session;

import de.kalypzo.pansync.paper.storage.Storage;
import de.kalypzo.pantheon.language.Language;
import java.util.concurrent.Executor;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;

/** What all sessions share. */
public record SessionContext(Plugin plugin, Storage storage, Executor mainThread, int version, Language language,
                             Logger log) {}
