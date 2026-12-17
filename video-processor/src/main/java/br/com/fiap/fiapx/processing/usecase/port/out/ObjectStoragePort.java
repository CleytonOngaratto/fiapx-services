package br.com.fiap.fiapx.processing.usecase.port.out;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

public interface ObjectStoragePort {

    void download(String objectKey, Path destination);

    Instant upload(Path source, String objectKey, String contentType, int frameCount);

    Optional<StoredArchive> describe(String objectKey);

    record StoredArchive(int frameCount, long sizeBytes, Instant expiresAt) {
    }
}
