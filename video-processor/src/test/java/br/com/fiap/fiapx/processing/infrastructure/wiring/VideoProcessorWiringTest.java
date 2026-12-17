package br.com.fiap.fiapx.processing.infrastructure.wiring;

import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.PROCESSED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.SUBMITTED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.WORK_EXCHANGE;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@QuarkusTest
@QuarkusTestResource(BrokerAndStorageResource.class)
class VideoProcessorWiringTest {

    private static final String PROBE_QUEUE = "wiring.processed.probe";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    Connection connection;

    @Inject
    S3Client s3;

    @InjectMock
    FrameExtractorPort extractor;

    @Test
    void readiness_reports_the_broker_connection() {
        given().when().get("/q/health/ready")
                .then().statusCode(200)
                .body("checks.name", org.hamcrest.Matchers.hasItem("rabbitmq-connection"));
    }

    @Test
    void consumes_a_submitted_video_and_publishes_the_processed_event() throws Exception {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        when(extractor.extractFrames(any(), any())).thenAnswer(invocation -> {
            Path outputDirectory = invocation.getArgument(1);
            Files.createDirectories(outputDirectory);
            Files.writeString(outputDirectory.resolve("frame_0001.png"), "quadro-1");
            Files.writeString(outputDirectory.resolve("frame_0002.png"), "quadro-2");
            return 2;
        });

        String videoId = "wiring-" + System.currentTimeMillis();
        String sourceKey = "videos/rm368677/%s/source.mp4".formatted(videoId);
        s3.putObject(PutObjectRequest.builder().bucket("fiapx-videos").key(sourceKey).build(),
                RequestBody.fromString("bytes-do-video"));

        try (Channel channel = connection.createChannel()) {
            channel.queueDeclare(PROBE_QUEUE, true, false, false, null);
            channel.queueBind(PROBE_QUEUE, WORK_EXCHANGE, PROCESSED_KEY);

            VideoSubmittedMessage message = new VideoSubmittedMessage(
                    "m-" + videoId, videoId, "rm368677", sourceKey,
                    "aluno@fiapx.local", Instant.now().toString());
            channel.basicPublish(WORK_EXCHANGE, SUBMITTED_KEY, null,
                    MAPPER.writeValueAsString(message).getBytes(StandardCharsets.UTF_8));

            VideoProcessedMessage processed = awaitProcessed(channel);
            assertNotNull(processed, "o worker nao publicou video.processed");
            assertEquals(videoId, processed.videoId());
            assertEquals(2, processed.frameCount());
            assertEquals("zips/rm368677/%s/frames.zip".formatted(videoId), processed.zipKey());
            assertTrue(processed.zipSizeBytes() > 0);

            assertEquals(processed.zipSizeBytes(), s3.headObject(HeadObjectRequest.builder()
                    .bucket("fiapx-zips").key(processed.zipKey()).build()).contentLength());
        }
    }

    private VideoProcessedMessage awaitProcessed(Channel channel) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            GetResponse response = channel.basicGet(PROBE_QUEUE, true);
            if (response != null) {
                return read(response);
            }
            TimeUnit.MILLISECONDS.sleep(200);
        }
        return null;
    }

    private VideoProcessedMessage read(GetResponse response) throws IOException {
        return MAPPER.readValue(response.getBody(), VideoProcessedMessage.class);
    }
}
