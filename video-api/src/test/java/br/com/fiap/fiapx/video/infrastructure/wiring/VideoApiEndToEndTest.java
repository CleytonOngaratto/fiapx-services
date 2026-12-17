package br.com.fiap.fiapx.video.infrastructure.wiring;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.anyOf;
import static org.hamcrest.CoreMatchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.shared.infrastructure.wiring.PlatformResource;
import br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@QuarkusTest
@QuarkusTestResource(PlatformResource.class)
class VideoApiEndToEndTest {

    private static final String OWNER = "rm368677";
    private static final String INTRUDER = "rm999999";
    private static final String ZIP_EXPIRES_AT = "2026-12-14T00:00:00Z";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static String ownerToken;
    private static String intruderToken;

    // @BeforeEach com guarda, e nao @BeforeAll: medido 2026-12-07, o @BeforeAll roda ANTES de o
    // QuarkusTestExtension apontar o RestAssured para a porta de teste, entao as chamadas
    // estaticas vao para a 8080 e morrem em "Connection refused" — que parece servidor fora e e
    // ordem de callback.
    @BeforeEach
    void signIn() {
        if (ownerToken == null) {
            ownerToken = registerAndLogin(OWNER);
            intruderToken = registerAndLogin(INTRUDER);
        }
    }

    @Inject
    Connection connection;

    @Inject
    S3Client s3;

    @Test
    void the_outbox_carries_one_submission_to_the_queue_and_the_result_closes_the_video()
            throws Exception {
        Map<String, Object> ticket = requestUpload();
        String videoId = (String) ticket.get("videoId");
        uploadBytes((String) ticket.get("uploadUrl"));

        assertEquals("RECEIVED", complete(videoId));

        try (Channel channel = connection.createChannel()) {
            Map<String, Object> submitted = awaitSubmitted(channel);
            assertNotNull(submitted, "o relay nao publicou video.submitted");
            assertEquals(videoId, submitted.get("videoId"));
            assertEquals(OWNER, submitted.get("ownerId"));
            assertEquals("videos/%s/%s/source.mp4".formatted(OWNER, videoId), submitted.get("sourceKey"));
            assertEquals(OWNER + "@fiap.com.br", submitted.get("recipientEmail"));

            assertEquals("QUEUED", awaitStatus(videoId, "QUEUED"));
            assertNull(channel.basicGet(MessagingTopology.SUBMITTED_QUEUE, true),
                    "a mesma linha do outbox foi publicada duas vezes");

            String zipKey = "zips/%s/%s/frames.zip".formatted(OWNER, videoId);
            publishProcessed(channel, "m-" + videoId, videoId, zipKey, 25, 7_340_032L);

            assertEquals("COMPLETED", awaitStatus(videoId, "COMPLETED"));
            Map<String, Object> video = findVideo(videoId);
            assertEquals(zipKey, video.get("zipKey"));
            assertEquals(25, video.get("frameCount"));
            assertEquals(7340032, ((Number) video.get("zipSizeBytes")).intValue());
            assertEquals(ZIP_EXPIRES_AT, video.get("zipExpiresAt"));
            assertNull(video.get("framesDone"));
            assertNull(video.get("framesTotal"));

            publishProcessed(channel, "m-" + videoId, videoId, "zips/outro/frames.zip", 99, 1L);
            publishFailed(channel, "f-" + videoId, videoId);
            TimeUnit.MILLISECONDS.sleep(1500);

            Map<String, Object> unchanged = findVideo(videoId);
            assertEquals("COMPLETED", unchanged.get("status"));
            assertEquals(zipKey, unchanged.get("zipKey"));
            assertEquals(25, unchanged.get("frameCount"));
            assertNull(unchanged.get("errorCode"));

            s3.putObject(PutObjectRequest.builder().bucket("fiapx-zips").key(zipKey).build(),
                    RequestBody.fromString("conteudo-do-zip"));
            assertEquals("conteudo-do-zip", download(videoId));
        }
    }

    @Test
    void a_failure_event_lands_on_the_video_with_its_error_code() throws Exception {
        Map<String, Object> ticket = requestUpload();
        String videoId = (String) ticket.get("videoId");
        uploadBytes((String) ticket.get("uploadUrl"));
        complete(videoId);

        try (Channel channel = connection.createChannel()) {
            assertNotNull(awaitSubmitted(channel), "o relay nao publicou video.submitted");
            publishFailed(channel, "f-" + videoId, videoId);

            assertEquals("FAILED", awaitStatus(videoId, "FAILED"));
            Map<String, Object> video = findVideo(videoId);
            assertEquals("NOT_A_VIDEO", video.get("errorCode"));
            assertEquals(3, video.get("attempts"));

            given().auth().oauth2(ownerToken)
                    .when().get("/videos/%s/download".formatted(videoId))
                    .then().statusCode(409);
        }
    }

    @Test
    void the_zip_of_another_owner_is_not_downloadable() throws Exception {
        Map<String, Object> ticket = requestUpload();
        String videoId = (String) ticket.get("videoId");
        uploadBytes((String) ticket.get("uploadUrl"));
        complete(videoId);

        try (Channel channel = connection.createChannel()) {
            assertNotNull(awaitSubmitted(channel), "o relay nao publicou video.submitted");
            String zipKey = "zips/%s/%s/frames.zip".formatted(OWNER, videoId);
            publishProcessed(channel, "m-" + videoId, videoId, zipKey, 25, 10L);
            assertEquals("COMPLETED", awaitStatus(videoId, "COMPLETED"));
        }

        given().auth().oauth2(intruderToken)
                .when().get("/videos/%s/download".formatted(videoId))
                .then().statusCode(403);
    }

    // 201 ou 409: a base do PlatformResource e compartilhada entre classes de teste, e a suite
    // BDD ja cadastra os mesmos dois usuarios. E a mesma tolerancia que o runner precisa ter.
    private static String registerAndLogin(String username) {
        given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"email\":\"%s@fiap.com.br\",\"password\":\"segredo123\"}"
                        .formatted(username, username))
                .when().post("/auth/register")
                .then().statusCode(anyOf(is(201), is(409)));

        return given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"password\":\"segredo123\"}".formatted(username))
                .when().post("/auth/login")
                .then().statusCode(200)
                .extract().path("accessToken");
    }

    private Map<String, Object> requestUpload() {
        return given().contentType(ContentType.JSON)
                .auth().oauth2(ownerToken)
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().as(Map.class);
    }

    private void uploadBytes(String uploadUrl) throws Exception {
        HttpResponse<Void> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(uploadUrl))
                        .header("Content-Type", "video/mp4")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[8192]))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        assertEquals(200, response.statusCode());
    }

    private String complete(String videoId) {
        return given().auth().oauth2(ownerToken)
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(202)
                .extract().path("status");
    }

    private String download(String videoId) throws Exception {
        String url = given().auth().oauth2(ownerToken)
                .when().get("/videos/%s/download".formatted(videoId))
                .then().statusCode(200)
                .extract().path("downloadUrl");

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.body();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> findVideo(String videoId) {
        return given().auth().oauth2(ownerToken)
                .when().get("/videos")
                .then().statusCode(200)
                .extract().jsonPath()
                .getList("findAll { it.videoId == '%s' }".formatted(videoId), Map.class)
                .getFirst();
    }

    private String awaitStatus(String videoId, String expected) throws InterruptedException {
        for (int attempt = 0; attempt < 100; attempt++) {
            String status = (String) findVideo(videoId).get("status");
            if (expected.equals(status)) {
                return status;
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        return (String) findVideo(videoId).get("status");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> awaitSubmitted(Channel channel) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            GetResponse response = channel.basicGet(MessagingTopology.SUBMITTED_QUEUE, true);
            if (response != null) {
                return MAPPER.readValue(response.getBody(), Map.class);
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        return null;
    }

    private void publishProcessed(Channel channel, String messageId, String videoId,
                                  String zipKey, int frameCount, long zipSizeBytes) throws IOException {
        publish(channel, MessagingTopology.PROCESSED_KEY, Map.of(
                "messageId", messageId,
                "videoId", videoId,
                "ownerId", OWNER,
                "zipKey", zipKey,
                "frameCount", frameCount,
                "zipSizeBytes", zipSizeBytes,
                "zipExpiresAt", ZIP_EXPIRES_AT,
                "processedAt", Instant.now().toString()));
    }

    private void publishFailed(Channel channel, String messageId, String videoId) throws IOException {
        publish(channel, MessagingTopology.FAILED_KEY, Map.of(
                "messageId", messageId,
                "videoId", videoId,
                "ownerId", OWNER,
                "errorCode", "NOT_A_VIDEO",
                "errorMessage", "sem stream de video",
                "attempts", 3,
                "failedAt", Instant.now().toString()));
    }

    private void publish(Channel channel, String routingKey, Map<String, Object> event)
            throws IOException {
        channel.basicPublish(MessagingTopology.WORK_EXCHANGE, routingKey, null,
                MAPPER.writeValueAsString(event).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void the_broker_connection_is_open() {
        assertTrue(connection.isOpen());
    }
}
