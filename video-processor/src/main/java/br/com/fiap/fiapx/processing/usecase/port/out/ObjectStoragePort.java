package br.com.fiap.fiapx.processing.usecase.port.out;

import java.nio.file.Path;
import java.time.Instant;

public interface ObjectStoragePort {

    void download(String objectKey, Path destination);

    Instant upload(Path source, String objectKey, String contentType);

    boolean exists(String objectKey);

    long sizeOf(String objectKey);

    Instant expirationOf(String objectKey);
}
