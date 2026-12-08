package br.com.fiap.fiapx.video.adapter.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.shared.infrastructure.wiring.PlatformResource;
import br.com.fiap.fiapx.shared.infrastructure.wiring.TestTokens;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(PlatformResource.class)
class VideoResourceTest {

    private static final String OWNER = "rm368677";
    private static final String INTRUDER = "rm999999";

    @InjectMock
    ObjectStoragePort storage;

    @BeforeEach
    void presignAnything() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://localhost:9090/signed", 900));
    }

    @Test
    void accepts_the_request_and_returns_the_upload_ticket() {
        given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then()
                .statusCode(202)
                .header("Location", containsString("/videos/"))
                .body("uploadUrl", is("http://localhost:9090/signed"))
                .body("objectKey", startsWith("videos/rm368677/"))
                .body("expiresInSeconds", is(900));
    }

    @Test
    void rejects_unsupported_format_with_400() {
        given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .body("{\"filename\":\"documento.pdf\",\"contentType\":\"application/pdf\"}")
                .when().post("/videos")
                .then()
                .statusCode(400)
                .body("error", is("invalid_request"));
    }

    @Test
    void rejects_blank_fields_with_400() {
        given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .body("{\"filename\":\"\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(400);
    }

    @Test
    void rejects_a_request_without_a_token_with_401() {
        given().contentType(ContentType.JSON)
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(401);
    }

    @Test
    void rejects_an_expired_token_with_401() {
        given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.expiredBearerFor(OWNER))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(401);
    }

    @Test
    void rejects_a_token_signed_for_another_issuer_with_401() {
        given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFromAnotherIssuer(OWNER))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(401);
    }

    @Test
    void lists_only_the_videos_of_the_asking_owner() {
        String videoId = requestUpload();

        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().get("/videos")
                .then().statusCode(200)
                .body("findAll { it.videoId == '%s' }.status".formatted(videoId),
                        is(java.util.List.of("AWAITING_UPLOAD")));

        given().auth().oauth2(TestTokens.bearerFor(INTRUDER))
                .when().get("/videos")
                .then().statusCode(200)
                .body("findAll { it.videoId == '%s' }".formatted(videoId), is(java.util.List.of()));
    }

    @Test
    void completing_a_video_of_another_owner_is_403() {
        String videoId = requestUpload();

        given().auth().oauth2(TestTokens.bearerFor(INTRUDER))
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(403).body("error", is("forbidden"));
    }

    @Test
    void completing_an_unknown_video_is_404() {
        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().post("/videos/11111111-2222-3333-4444-555555555555/complete")
                .then().statusCode(404).body("error", is("not_found"));
    }

    @Test
    void completing_a_video_whose_bytes_never_arrived_is_400() {
        String videoId = requestUpload();
        when(storage.sourceExists(any())).thenReturn(false);

        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(400).body("error", is("invalid_request"));
    }

    @Test
    void downloading_a_video_still_awaiting_the_upload_is_409() {
        String videoId = requestUpload();

        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().get("/videos/%s/download".formatted(videoId))
                .then().statusCode(409).body("error", is("zip_not_ready"));
    }

    @Test
    void the_same_idempotency_key_returns_the_same_video_id() {
        String key = "chave-" + java.util.UUID.randomUUID();

        String first = requestUploadWith(key);
        String retry = requestUploadWith(key);

        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().get("/videos")
                .then().statusCode(200)
                .body("findAll { it.videoId == '%s' }.size()".formatted(first), is(1));

        org.junit.jupiter.api.Assertions.assertEquals(first, retry);
    }

    // As sondas do chart sao httpGet nestes dois caminhos e nao mandam token. Se o
    // @Authenticated do VideoResource os alcancasse, a startupProbe falharia 30 vezes e o pod
    // entraria em CrashLoop — sem nenhum sinal no build.
    @Test
    void health_endpoints_answer_200_without_a_token() {
        given().when().get("/q/health/live").then().statusCode(200);
        given().when().get("/q/health/ready").then().statusCode(200);
    }

    private String requestUploadWith(String idempotencyKey) {
        return given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .header("Idempotency-Key", idempotencyKey)
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().path("videoId");
    }

    private String requestUpload() {
        return given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().path("videoId");
    }
}
