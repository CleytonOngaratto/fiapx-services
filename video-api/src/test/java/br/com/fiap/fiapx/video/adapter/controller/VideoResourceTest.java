package br.com.fiap.fiapx.video.adapter.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.infrastructure.wiring.PlatformResource;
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
                .header("X-Owner-Id", OWNER)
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
                .header("X-Owner-Id", OWNER)
                .body("{\"filename\":\"documento.pdf\",\"contentType\":\"application/pdf\"}")
                .when().post("/videos")
                .then()
                .statusCode(400)
                .body("error", is("invalid_request"));
    }

    @Test
    void rejects_blank_fields_with_400() {
        given().contentType(ContentType.JSON)
                .header("X-Owner-Id", OWNER)
                .body("{\"filename\":\"\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(400);
    }

    @Test
    void rejects_a_request_without_the_owner_header() {
        given().contentType(ContentType.JSON)
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(400);
    }

    @Test
    void lists_only_the_videos_of_the_asking_owner() {
        String videoId = requestUpload();

        given().header("X-Owner-Id", OWNER)
                .when().get("/videos")
                .then().statusCode(200)
                .body("findAll { it.videoId == '%s' }.status".formatted(videoId),
                        is(java.util.List.of("AWAITING_UPLOAD")));

        given().header("X-Owner-Id", "rm999999")
                .when().get("/videos")
                .then().statusCode(200)
                .body("findAll { it.videoId == '%s' }".formatted(videoId), is(java.util.List.of()));
    }

    @Test
    void completing_a_video_of_another_owner_is_403() {
        String videoId = requestUpload();

        given().header("X-Owner-Id", "rm999999")
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(403).body("error", is("forbidden"));
    }

    @Test
    void completing_an_unknown_video_is_404() {
        given().header("X-Owner-Id", OWNER)
                .when().post("/videos/11111111-2222-3333-4444-555555555555/complete")
                .then().statusCode(404).body("error", is("not_found"));
    }

    @Test
    void completing_a_video_whose_bytes_never_arrived_is_400() {
        String videoId = requestUpload();
        when(storage.sourceExists(any())).thenReturn(false);

        given().header("X-Owner-Id", OWNER)
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(400).body("error", is("invalid_request"));
    }

    @Test
    void downloading_a_video_still_awaiting_the_upload_is_409() {
        String videoId = requestUpload();

        given().header("X-Owner-Id", OWNER)
                .when().get("/videos/%s/download".formatted(videoId))
                .then().statusCode(409).body("error", is("zip_not_ready"));
    }

    @Test
    void health_is_up() {
        given().when().get("/q/health/ready").then().statusCode(200);
    }

    private String requestUpload() {
        return given().contentType(ContentType.JSON)
                .header("X-Owner-Id", OWNER)
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().path("videoId");
    }
}
