package br.com.fiap.fiapx.processing.adapter.gateway;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.usecase.port.out.ArchiverPort;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class ZipArchiverGateway implements ArchiverPort {

    private final int compressionLevel;

    public ZipArchiverGateway(
            @ConfigProperty(name = "fiapx.zip.compression-level") int compressionLevel) {
        this.compressionLevel = compressionLevel;
    }

    @Override
    public long archive(Path sourceDirectory, Path archiveFile) {
        try {
            List<Path> entries = sortedEntries(sourceDirectory);
            try (OutputStream out = Files.newOutputStream(archiveFile);
                 ZipOutputStream zip = new ZipOutputStream(out)) {
                zip.setLevel(compressionLevel);
                for (Path entry : entries) {
                    zip.putNextEntry(new ZipEntry(entry.getFileName().toString()));
                    Files.copy(entry, zip);
                    zip.closeEntry();
                }
            }
            return Files.size(archiveFile);
        } catch (IOException e) {
            throw new ProcessingException(ProcessingErrorCode.ARCHIVE_FAILED,
                    "falha ao compactar " + sourceDirectory, e);
        }
    }

    private List<Path> sortedEntries(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }
}
