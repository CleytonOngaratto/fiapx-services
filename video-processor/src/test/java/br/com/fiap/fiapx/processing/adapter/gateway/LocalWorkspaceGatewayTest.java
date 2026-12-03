package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalWorkspaceGatewayTest {

    @TempDir
    Path tempDir;

    @Test
    void creates_and_discards_a_workspace_with_its_content() throws IOException {
        LocalWorkspaceGateway gateway = new LocalWorkspaceGateway(tempDir.toString());

        Path workspace = gateway.create("v1");
        Files.createDirectories(workspace.resolve("frames"));
        Files.writeString(workspace.resolve("frames/frame_0001.png"), "x");
        assertTrue(Files.exists(workspace));

        gateway.discard(workspace);
        assertFalse(Files.exists(workspace));
    }

    @Test
    void discarding_something_absent_is_harmless() {
        LocalWorkspaceGateway gateway = new LocalWorkspaceGateway(tempDir.toString());

        assertDoesNotThrow(() -> gateway.discard(null));
        assertDoesNotThrow(() -> gateway.discard(tempDir.resolve("nunca-existiu")));
    }
}
