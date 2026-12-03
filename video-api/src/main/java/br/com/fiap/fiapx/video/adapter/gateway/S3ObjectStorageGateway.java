package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@ApplicationScoped
public class S3ObjectStorageGateway implements ObjectStoragePort {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String videosBucket;
    private final String zipsBucket;
    private final int uploadTtlSeconds;
    private final int downloadTtlSeconds;

    public S3ObjectStorageGateway(
            S3Client client,
            S3Presigner presigner,
            @ConfigProperty(name = "fiapx.s3.bucket-videos") String videosBucket,
            @ConfigProperty(name = "fiapx.s3.bucket-zips") String zipsBucket,
            @ConfigProperty(name = "fiapx.s3.upload-ttl-seconds") int uploadTtlSeconds,
            @ConfigProperty(name = "fiapx.s3.download-ttl-seconds") int downloadTtlSeconds) {
        this.client = client;
        this.presigner = presigner;
        this.videosBucket = videosBucket;
        this.zipsBucket = zipsBucket;
        this.uploadTtlSeconds = uploadTtlSeconds;
        this.downloadTtlSeconds = downloadTtlSeconds;
    }

    @Override
    public PresignedUpload presignUpload(String objectKey, String contentType) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(videosBucket)
                .key(objectKey)
                .contentType(contentType)
                .build();

        PutObjectPresignRequest request = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(uploadTtlSeconds))
                .putObjectRequest(put)
                .build();

        return new PresignedUpload(
                presigner.presignPutObject(request).url().toString(), uploadTtlSeconds);
    }

    @Override
    public PresignedDownload presignZipDownload(String objectKey) {
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(zipsBucket)
                .key(objectKey)
                .build();

        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(downloadTtlSeconds))
                .getObjectRequest(get)
                .build();

        return new PresignedDownload(
                presigner.presignGetObject(request).url().toString(), downloadTtlSeconds);
    }

    @Override
    public boolean sourceExists(String objectKey) {
        return exists(videosBucket, objectKey);
    }

    @Override
    public boolean zipExists(String objectKey) {
        return exists(zipsBucket, objectKey);
    }

    // O S3 real responde 404 sem corpo no HEAD de chave ausente, e o SDK traduz isso para
    // S3Exception generica em vez de NoSuchKeyException: tratar so a segunda deixaria o
    // 410 Gone do download virar 500 contra a AWS.
    private boolean exists(String bucket, String objectKey) {
        try {
            client.headObject(HeadObjectRequest.builder().bucket(bucket).key(objectKey).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw e;
        }
    }
}
