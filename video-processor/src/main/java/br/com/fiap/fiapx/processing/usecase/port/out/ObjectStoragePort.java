package br.com.fiap.fiapx.processing.usecase.port.out;

import java.nio.file.Path;

public interface ObjectStoragePort {

    void download(String objectKey, Path destination);

    void upload(Path source, String objectKey, String contentType);

    boolean exists(String objectKey);

    long sizeOf(String objectKey);
}
