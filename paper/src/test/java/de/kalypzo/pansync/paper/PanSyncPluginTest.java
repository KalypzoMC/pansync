package de.kalypzo.pansync.paper;

import static org.assertj.core.api.Assertions.assertThat;

import de.kalypzo.pansync.paper.husksync.ImportMessage;
import de.kalypzo.pansync.paper.session.SessionMessage;
import de.kalypzo.pantheon.language.LanguageAssertions;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PanSyncPluginTest {

    @Test
    void everyTextExistsInEveryLanguage() {
        LanguageAssertions.assertComplete("pansync", PanSyncMessage.class, SessionMessage.class, ImportMessage.class);
    }

    /** Without Pantheon these have to load nevertheless, they keep the players out. */
    @Test
    void theGateDoesNotNeedPantheon() throws Exception {
        for (Class<?> type : List.of(PanSyncPlugin.class, LoginGate.class)) {
            try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
                assertThat(new String(in.readAllBytes(), StandardCharsets.ISO_8859_1)).doesNotContain("de/kalypzo/pantheon");
            }
        }
    }

    @Test
    void theNodeIsNamedAsPantheonNamesIt(@TempDir Path folder) throws Exception {
        Path config = Files.writeString(folder.resolve("config.yml"), "agora-address: agora:9090\nnode-id: farmwelt\n");
        assertThat(PanSyncRuntime.nodeId(Map.of("HOME", "x", "PANTHEON_NODE_ID", ""), config)).isEqualTo("farmwelt");
        assertThat(PanSyncRuntime.nodeId(Map.of("PANTHEON_NODE_ID", " citybuild "), config)).isEqualTo("citybuild");
        assertThat(PanSyncRuntime.nodeId(Map.of("PANTHEON_BACKEND", "memory"), config))
                .as("one variable is enough for Pantheon to ignore the file").isEqualTo("local");
        assertThat(PanSyncRuntime.nodeId(Map.of(), folder.resolve("missing.yml"))).isEqualTo("local");
    }
}
