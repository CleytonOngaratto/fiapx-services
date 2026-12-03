package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipArchiverGatewayTest {

    @TempDir
    Path tempDir;

    @Test
    void archives_every_frame_in_order() throws IOException {
        Path frames = Files.createDirectories(tempDir.resolve("frames"));
        for (int i = 1; i <= 3; i++) {
            Files.writeString(frames.resolve("frame_%04d.png".formatted(i)), "quadro " + i);
        }
        Path archive = tempDir.resolve("frames.zip");

        long size = new ZipArchiverGateway(0).archive(frames, archive);

        assertTrue(size > 0);
        assertEquals(Files.size(archive), size);
        assertEquals(List.of("frame_0001.png", "frame_0002.png", "frame_0003.png"), entriesOf(archive));
    }

    @Test
    void a_missing_directory_is_a_retryable_archive_failure() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> new ZipArchiverGateway(0)
                        .archive(tempDir.resolve("nao-existe"), tempDir.resolve("x.zip")));

        assertEquals(ProcessingErrorCode.ARCHIVE_FAILED, error.errorCode());
        assertTrue(error.retryable());
    }

    private List<String> entriesOf(Path archive) throws IOException {
        List<String> names = new ArrayList<>();
        try (InputStream in = Files.newInputStream(archive);
             ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        }
        return names;
    }
}
