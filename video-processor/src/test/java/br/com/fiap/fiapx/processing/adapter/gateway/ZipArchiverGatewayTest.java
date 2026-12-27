package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipArchiverGatewayTest {

    @TempDir
    Path tempDir;

    @Test
    void archives_every_frame_keeping_its_name_and_its_bytes() throws IOException {
        Path frames = Files.createDirectories(tempDir.resolve("frames"));
        for (int i = 1; i <= 3; i++) {
            Files.writeString(frames.resolve("frame_%04d.png".formatted(i)), "quadro " + i);
        }
        Path archive = tempDir.resolve("frames.zip");

        long size = new ZipArchiverGateway(0).archive(frames, archive);

        assertTrue(size > 0);
        assertEquals(Files.size(archive), size);

        Map<String, String> entries = entriesOf(archive);
        assertEquals(List.of("frame_0001.png", "frame_0002.png", "frame_0003.png"),
                List.copyOf(entries.keySet()));
        assertEquals(Map.of(
                "frame_0001.png", "quadro 1",
                "frame_0002.png", "quadro 2",
                "frame_0003.png", "quadro 3"), entries);
    }

    @Test
    void a_higher_compression_level_produces_a_smaller_archive() throws IOException {
        Path frames = Files.createDirectories(tempDir.resolve("frames"));
        Files.writeString(frames.resolve("frame_0001.png"), "a".repeat(20_000));

        long stored = new ZipArchiverGateway(0).archive(frames, tempDir.resolve("stored.zip"));
        long deflated = new ZipArchiverGateway(9).archive(frames, tempDir.resolve("deflated.zip"));

        assertTrue(deflated < stored / 10);
    }

    @Test
    void a_missing_directory_is_a_retryable_archive_failure() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> new ZipArchiverGateway(0)
                        .archive(tempDir.resolve("nao-existe"), tempDir.resolve("x.zip")));

        assertEquals(ProcessingErrorCode.ARCHIVE_FAILED, error.errorCode());
        assertTrue(error.retryable());
    }

    private Map<String, String> entriesOf(Path archive) throws IOException {
        Map<String, String> contents = new LinkedHashMap<>();
        try (InputStream in = Files.newInputStream(archive);
             ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                zip.transferTo(body);
                contents.put(entry.getName(), body.toString(StandardCharsets.UTF_8));
            }
        }
        return contents;
    }
}
