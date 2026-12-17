package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.adobe.testing.s3mock.testcontainers.S3MockContainer;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

class S3ObjectStorageGatewayTest {

    private static final String VIDEOS = "fiapx-videos";
    private static final String ZIPS = "fiapx-zips";

    private static S3MockContainer storage;
    private static S3Client client;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void startStorage() {
        storage = new S3MockContainer("latest");
        storage.withInitialBuckets(VIDEOS + "," + ZIPS);
        storage.start();

        client = S3Client.builder()
                .endpointOverride(URI.create(storage.getHttpEndpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test", "test")))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @AfterAll
    static void stopStorage() {
        if (client != null) {
            client.close();
        }
        storage.stop();
    }

    private S3ObjectStorageGateway gateway() {
        return new S3ObjectStorageGateway(client, VIDEOS, ZIPS);
    }

    @Test
    void downloads_the_source_video_from_the_videos_bucket() throws Exception {
        byte[] content = "conteudo-do-video".getBytes(StandardCharsets.UTF_8);
        client.putObject(PutObjectRequest.builder()
                .bucket(VIDEOS).key("videos/rm368677/v1/source.mp4").build(),
                RequestBody.fromBytes(content));
        Path destination = tempDir.resolve("source");

        gateway().download("videos/rm368677/v1/source.mp4", destination);

        assertArrayEquals(content, Files.readAllBytes(destination));
    }

    @Test
    void uploads_the_archive_to_the_zips_bucket_and_reports_its_size() throws Exception {
        Path archive = tempDir.resolve("frames.zip");
        Files.writeString(archive, "pacote-de-quadros");
        String key = "zips/rm368677/v2/frames.zip";

        S3ObjectStorageGateway gateway = gateway();
        gateway.upload(archive, key, "application/zip");

        assertTrue(gateway.exists(key));
        assertEquals(Files.size(archive), gateway.sizeOf(key));
    }

    // O S3Mock aceita e rele put-bucket-lifecycle-configuration e NAO aplica (medido 2026-12-04),
    // entao a expiracao so existe contra o S3 real. Esta assercao guarda o contrato do null.
    @Test
    void reports_no_expiration_because_the_mock_annotates_none() throws Exception {
        Path archive = tempDir.resolve("sem-expiracao.zip");
        Files.writeString(archive, "pacote-de-quadros");
        String key = "zips/rm368677/v3/frames.zip";

        S3ObjectStorageGateway gateway = gateway();

        assertNull(gateway.upload(archive, key, "application/zip"));
        assertNull(gateway.expirationOf(key));
    }

    @Test
    void an_absent_archive_has_no_expiration_either() {
        assertNull(gateway().expirationOf("zips/rm368677/nao-existe/frames.zip"));
    }

    @Test
    void an_absent_archive_is_reported_as_missing_with_size_zero() {
        S3ObjectStorageGateway gateway = gateway();

        assertFalse(gateway.exists("zips/rm368677/nao-existe/frames.zip"));
        assertEquals(0L, gateway.sizeOf("zips/rm368677/nao-existe/frames.zip"));
    }
}
