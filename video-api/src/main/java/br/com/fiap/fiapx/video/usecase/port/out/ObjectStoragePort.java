package br.com.fiap.fiapx.video.usecase.port.out;

public interface ObjectStoragePort {

    PresignedUpload presignUpload(String objectKey, String contentType);

    PresignedDownload presignZipDownload(String objectKey);

    boolean sourceExists(String objectKey);

    boolean zipExists(String objectKey);

    record PresignedUpload(String url, int expiresInSeconds) {}

    record PresignedDownload(String url, int expiresInSeconds) {}
}
