package de.kalypzo.pansync.paper;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PanSyncPluginTest {

    @Test
    void theNodeIsNamedAsPantheonNamesIt(@TempDir Path folder) throws Exception {
        Path config = Files.writeString(folder.resolve("config.yml"), "agora-address: agora:9090\nnode-id: farmwelt\n");
        assertThat(PanSyncPlugin.nodeId(Map.of("HOME", "x", "PANTHEON_NODE_ID", ""), config)).isEqualTo("farmwelt");
        assertThat(PanSyncPlugin.nodeId(Map.of("PANTHEON_NODE_ID", " citybuild "), config)).isEqualTo("citybuild");
        assertThat(PanSyncPlugin.nodeId(Map.of("PANTHEON_BACKEND", "memory"), config))
                .as("one variable is enough for Pantheon to ignore the file").isEqualTo("local");
        assertThat(PanSyncPlugin.nodeId(Map.of(), folder.resolve("missing.yml"))).isEqualTo("local");
    }
}
