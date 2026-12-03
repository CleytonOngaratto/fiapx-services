package br.com.fiap.fiapx.video.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import br.com.fiap.fiapx.video.usecase.port.in.ApplyProcessingResultUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VideoResultHandlerTest {

    private static final UUID VIDEO_ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");

    private final ApplyProcessingResultUseCase applyResult = mock(ApplyProcessingResultUseCase.class);
    private final VideoResultHandler handler = handler();

    @Test
    void applies_a_processed_event() {
        handler.handle(MessagingTopology.PROCESSED_KEY, body("""
                {"messageId":"m-1","videoId":"%s","ownerId":"rm368677",
                 "zipKey":"zips/rm368677/x/frames.zip","frameCount":25,"zipSizeBytes":7340032,
                 "processedAt":"2026-12-03T12:00:00Z"}""".formatted(VIDEO_ID)));

        verify(applyResult).applyProcessed("m-1", VIDEO_ID, "zips/rm368677/x/frames.zip", 25, 7340032L);
    }

    @Test
    void applies_a_failed_event() {
        handler.handle(MessagingTopology.FAILED_KEY, body("""
                {"messageId":"f-1","videoId":"%s","ownerId":"rm368677","errorCode":"NOT_A_VIDEO",
                 "errorMessage":"sem stream de video","attempts":3,
                 "failedAt":"2026-12-03T12:00:00Z"}""".formatted(VIDEO_ID)));

        verify(applyResult).applyFailed("f-1", VIDEO_ID, "NOT_A_VIDEO", "sem stream de video", 3);
    }

    @Test
    void refuses_an_unknown_routing_key() {
        MalformedResultException failure = assertThrows(MalformedResultException.class,
                () -> handler.handle("video.inventado", body("{}")));

        assertEquals(true, failure.getMessage().contains("video.inventado"));
        verifyNoInteractions(applyResult);
    }

    @Test
    void refuses_a_body_that_is_not_json() {
        assertThrows(MalformedResultException.class,
                () -> handler.handle(MessagingTopology.PROCESSED_KEY, body("nao sou json")));
        verifyNoInteractions(applyResult);
    }

    @Test
    void refuses_an_event_without_a_message_id() {
        assertThrows(MalformedResultException.class,
                () -> handler.handle(MessagingTopology.PROCESSED_KEY, body("""
                        {"videoId":"%s","zipKey":"zips/x.zip","frameCount":1,"zipSizeBytes":1}"""
                        .formatted(VIDEO_ID))));
        verifyNoInteractions(applyResult);
    }

    @Test
    void refuses_an_event_whose_video_id_is_not_a_uuid() {
        assertThrows(MalformedResultException.class,
                () -> handler.handle(MessagingTopology.PROCESSED_KEY, body("""
                        {"messageId":"m-1","videoId":"wiring-123","zipKey":"zips/x.zip",
                         "frameCount":1,"zipSizeBytes":1}""")));
        verifyNoInteractions(applyResult);
    }

    @Test
    void refuses_a_processed_event_without_a_zip_key() {
        assertThrows(MalformedResultException.class,
                () -> handler.handle(MessagingTopology.PROCESSED_KEY, body("""
                        {"messageId":"m-1","videoId":"%s","frameCount":1,"zipSizeBytes":1}"""
                        .formatted(VIDEO_ID))));
        verify(applyResult, never()).applyProcessed(any(), any(), any(), anyInt(), anyLong());
    }

    private VideoResultHandler handler() {
        VideoResultHandler created = new VideoResultHandler();
        created.applyResult = applyResult;
        created.objectMapper = new ObjectMapper();
        return created;
    }

    private byte[] body(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }
}
