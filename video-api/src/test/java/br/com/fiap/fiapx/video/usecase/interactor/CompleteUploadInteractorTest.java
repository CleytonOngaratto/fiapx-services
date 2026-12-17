package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.domain.entity.IllegalStateTransitionException;
import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.usecase.port.out.EventSerializerPort;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompleteUploadInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final UUID VIDEO_ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");
    private static final String SOURCE_KEY = "videos/rm368677/%s/source.mp4".formatted(VIDEO_ID);
    private static final String EMAIL = "aluno@fiapx.local";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ObjectStoragePort storage = mock(ObjectStoragePort.class);
    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final RecordingOutbox outbox = new RecordingOutbox();
    private final EventSerializerPort serializer = event -> serialize(event);
    private final CompleteUploadInteractor interactor = new CompleteUploadInteractor(
            videos, storage, outbox, serializer, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void givenAnAwaitingVideo() {
        videos.save(Video.awaitingUpload(
                VIDEO_ID, "rm368677", "palestra.mp4", "video/mp4", SOURCE_KEY, NOW));
        when(storage.sourceExists(any())).thenReturn(true);
    }

    @Test
    void moves_to_received_and_writes_one_outbox_row() throws Exception {
        Video received = interactor.complete(VIDEO_ID, "rm368677", EMAIL);

        assertEquals(VideoStatus.RECEIVED, received.status());
        assertEquals(VideoStatus.RECEIVED, videos.findById(VIDEO_ID).orElseThrow().status());
        assertEquals(1, outbox.rows().size());

        RecordingOutbox.Row row = outbox.rows().getFirst();
        assertEquals(VIDEO_ID, row.aggregateId());
        assertEquals("video.submitted", row.routingKey());

        Map<String, Object> payload = MAPPER.readValue(row.payload(), Map.class);
        assertEquals(VIDEO_ID.toString(), payload.get("videoId"));
        assertEquals("rm368677", payload.get("ownerId"));
        assertEquals(SOURCE_KEY, payload.get("sourceKey"));
        assertEquals(NOW.toString(), payload.get("submittedAt"));
        assertEquals(EMAIL, payload.get("recipientEmail"));
        assertTrue(payload.get("messageId") instanceof String id && !id.isBlank());
    }

    // Token emitido antes do claim existir chega aqui sem e-mail, e Map.of rejeita valor nulo:
    // o campo tem de viajar nulo ate o notifier, que entao cai no endereco derivado.
    @Test
    void carries_a_null_recipient_without_refusing_the_upload() throws Exception {
        interactor.complete(VIDEO_ID, "rm368677", null);

        Map<String, Object> payload = MAPPER.readValue(
                outbox.rows().getFirst().payload(), Map.class);
        assertTrue(payload.containsKey("recipientEmail"));
        assertNull(payload.get("recipientEmail"));
    }

    @Test
    void refuses_a_video_of_another_owner() {
        assertThrows(VideoAccessDeniedException.class, () -> interactor.complete(VIDEO_ID, "rm999999", EMAIL));
        assertEquals(VideoStatus.AWAITING_UPLOAD, videos.findById(VIDEO_ID).orElseThrow().status());
        assertTrue(outbox.rows().isEmpty());
    }

    @Test
    void refuses_an_unknown_video() {
        assertThrows(VideoNotFoundException.class,
                () -> interactor.complete(UUID.randomUUID(), "rm368677", EMAIL));
    }

    @Test
    void refuses_to_queue_a_video_whose_bytes_never_arrived() {
        when(storage.sourceExists(any())).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> interactor.complete(VIDEO_ID, "rm368677", EMAIL));
        assertEquals(VideoStatus.AWAITING_UPLOAD, videos.findById(VIDEO_ID).orElseThrow().status());
        assertTrue(outbox.rows().isEmpty());
    }

    @Test
    void the_second_complete_does_not_produce_a_second_event() {
        interactor.complete(VIDEO_ID, "rm368677", EMAIL);

        assertThrows(IllegalStateTransitionException.class,
                () -> interactor.complete(VIDEO_ID, "rm368677", EMAIL));
        assertEquals(1, outbox.rows().size());
    }

    private static String serialize(Object event) {
        try {
            return MAPPER.writeValueAsString(event);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
