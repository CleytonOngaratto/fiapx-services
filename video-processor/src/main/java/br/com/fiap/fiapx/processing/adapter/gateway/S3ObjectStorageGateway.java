package br.com.fiap.fiapx.processing.adapter.gateway;

import br.com.fiap.fiapx.processing.usecase.port.out.ObjectStoragePort;
import jakarta.enterprise.context.ApplicationScoped;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

// O worker NAO tem metodo de remocao, e isso e deliberado: se ele apagasse o video de entrada
// depois de processar e o ack se perdesse, a reentrega nao acharia a entrada e falharia para
// sempre. A retencao pertence ao video-api e as lifecycle rules do bucket.
@ApplicationScoped
public class S3ObjectStorageGateway implements ObjectStoragePort {

    private static final String FRAME_COUNT_METADATA = "frame-count";

    private final S3Client client;
    private final String videosBucket;
    private final String zipsBucket;

    public S3ObjectStorageGateway(
            S3Client client,
            @ConfigProperty(name = "fiapx.s3.bucket-videos") String videosBucket,
            @ConfigProperty(name = "fiapx.s3.bucket-zips") String zipsBucket) {
        this.client = client;
        this.videosBucket = videosBucket;
        this.zipsBucket = zipsBucket;
    }

    @Override
    public void download(String objectKey, Path destination) {
        client.getObject(GetObjectRequest.builder()
                .bucket(videosBucket)
                .key(objectKey)
                .build(), destination);
    }

    @Override
    public Instant upload(Path source, String objectKey, String contentType, int frameCount) {
        PutObjectResponse response = client.putObject(PutObjectRequest.builder()
                .bucket(zipsBucket)
                .key(objectKey)
                .contentType(contentType)
                .metadata(Map.of(FRAME_COUNT_METADATA, Integer.toString(frameCount)))
                .build(), RequestBody.fromFile(source));
        return ObjectExpiration.parse(response.expiration());
    }

    @Override
    public Optional<StoredArchive> describe(String objectKey) {
        HeadObjectResponse response = head(objectKey);
        if (response == null) {
            return Optional.empty();
        }
        return Optional.of(new StoredArchive(frameCountOf(response), response.contentLength(),
                ObjectExpiration.parse(response.expiration())));
    }

    // O S3 devolve a metadata do usuario em minuscula e sem o prefixo x-amz-meta-. Zip gravado
    // por worker anterior a esta anotacao nao traz o campo, e ai 0 e o unico valor que podemos
    // afirmar: e o mesmo que a reentrega ja reportava, nao uma regressao nova.
    private static int frameCountOf(HeadObjectResponse response) {
        Map<String, String> metadata = response.metadata();
        String value = metadata == null ? null : metadata.get(FRAME_COUNT_METADATA);
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private HeadObjectResponse head(String objectKey) {
        try {
            return client.headObject(HeadObjectRequest.builder()
                    .bucket(zipsBucket)
                    .key(objectKey)
                    .build());
        } catch (NoSuchKeyException e) {
            return null;
        }
    }
}
