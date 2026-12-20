package br.com.fiap.fiapx.video.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VideoTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-03T12:00:30Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-14T00:00:00Z");
    private static final UUID ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");

    private final Video awaiting = Video.awaitingUpload(
            ID, "rm368677", "palestra.mp4", "video/mp4", "videos/rm368677/x/source.mp4", NOW);

    @Test
    void walks_the_happy_path_of_the_state_machine() {
        Video completed = awaiting.uploadCompleted(NOW).queued(NOW).processed("zips/x.zip", 25, 10L, EXPIRES_AT, LATER);

        assertEquals(VideoStatus.COMPLETED, completed.status());
        assertEquals("zips/x.zip", completed.zipKey());
        assertEquals(25, completed.frameCount());
        assertEquals(10L, completed.zipSizeBytes());
        assertEquals(NOW, completed.createdAt());
        assertEquals(LATER, completed.updatedAt());
        assertEquals(EXPIRES_AT, completed.zipExpiresAt());
        assertTrue(completed.downloadable());
    }

    @Test
    void walks_the_happy_path_through_processing() {
        Video completed = awaiting.uploadCompleted(NOW).queued(NOW).processingStarted(NOW)
                .processed("zips/x.zip", 25, 10L, EXPIRES_AT, LATER);

        assertEquals(VideoStatus.COMPLETED, completed.status());
        assertEquals(LATER, completed.updatedAt());
        assertTrue(completed.downloadable());
    }

    @Test
    void a_processing_video_still_reaches_failed() {
        Video failed = awaiting.uploadCompleted(NOW).queued(NOW).processingStarted(NOW)
                .failed("EXTRACTION_FAILED", "ffmpeg saiu 1", 3, LATER);

        assertEquals(VideoStatus.FAILED, failed.status());
        assertEquals(3, failed.attempts());
    }

    // Reentrega publica um segundo video.processing: a guarda e o que impede a trilha de
    // virar transicao, e sem esta asercao PROCESSING -> PROCESSING passaria despercebido.
    @Test
    void processing_cannot_be_entered_twice() {
        Video processing = awaiting.uploadCompleted(NOW).queued(NOW).processingStarted(NOW);

        assertFalse(processing.canTransitionTo(VideoStatus.PROCESSING));
        assertThrows(IllegalStateTransitionException.class,
                () -> processing.processingStarted(LATER));
    }

    @Test
    void processing_cannot_be_reached_before_the_queue() {
        Video uploaded = awaiting.uploadCompleted(NOW);

        assertFalse(uploaded.canTransitionTo(VideoStatus.PROCESSING));
        assertThrows(IllegalStateTransitionException.class,
                () -> uploaded.processingStarted(NOW));
    }

    @Test
    void a_terminal_video_never_transitions_again() {
        Video completed = awaiting.uploadCompleted(NOW).queued(NOW).processed("zips/x.zip", 1, 1L, null, NOW);

        assertTrue(completed.status().terminal());
        assertThrows(IllegalStateTransitionException.class, () -> completed.failed("X", "y", 1, LATER));
        assertThrows(IllegalStateTransitionException.class, () -> completed.queued(LATER));
    }

    @Test
    void a_failed_video_stays_failed() {
        Video failed = awaiting.uploadCompleted(NOW).queued(NOW).failed("NOT_A_VIDEO", "sem video", 1, NOW);

        assertTrue(failed.status().terminal());
        assertFalse(failed.downloadable());
        assertThrows(IllegalStateTransitionException.class,
                () -> failed.processed("zips/x.zip", 1, 1L, null, LATER));
    }

    @Test
    void the_queue_cannot_be_skipped() {
        assertThrows(IllegalStateTransitionException.class, () -> awaiting.queued(NOW));
        assertThrows(IllegalStateTransitionException.class,
                () -> awaiting.processed("zips/x.zip", 1, 1L, null, NOW));
    }

    @Test
    void ownership_is_exact() {
        assertTrue(awaiting.ownedBy("rm368677"));
        assertFalse(awaiting.ownedBy("rm3686770"));
        assertFalse(awaiting.ownedBy("RM368677"));
    }

    @Test
    void a_completed_video_without_a_zip_is_not_downloadable() {
        assertFalse(awaiting.downloadable());
        assertFalse(awaiting.uploadCompleted(NOW).downloadable());
    }
}
