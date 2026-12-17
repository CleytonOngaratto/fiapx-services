package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.usecase.port.in.ApplyProcessingResultUseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApplyProcessingResultInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final UUID VIDEO_ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");
    private static final String ZIP_KEY = "zips/rm368677/%s/frames.zip".formatted(VIDEO_ID);
    private static final Instant ZIP_EXPIRES_AT = Instant.parse("2026-12-14T00:00:00Z");

    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final InMemoryInbox inbox = new InMemoryInbox();
    private final ApplyProcessingResultInteractor interactor =
            new ApplyProcessingResultInteractor(videos, inbox, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void givenAQueuedVideo() {
        videos.save(Video.awaitingUpload(VIDEO_ID, "rm368677", "palestra.mp4", "video/mp4",
                        "videos/rm368677/%s/source.mp4".formatted(VIDEO_ID), NOW)
                .uploadCompleted(NOW)
                .queued(NOW));
    }

    @Test
    void completes_the_video_with_the_zip_data() {
        applyProcessed("m-1", VIDEO_ID, ZIP_KEY, 25, 7_340_032L);

        Video video = videos.findById(VIDEO_ID).orElseThrow();
        assertEquals(VideoStatus.COMPLETED, video.status());
        assertEquals(ZIP_KEY, video.zipKey());
        assertEquals(25, video.frameCount());
        assertEquals(7_340_032L, video.zipSizeBytes());
        assertNull(video.errorCode());
        assertNull(video.zipExpiresAt());
    }

    @Test
    void stores_the_zip_expiration_that_came_in_the_event() {
        interactor.applyProcessed(new ApplyProcessingResultUseCase.Processed(
                "m-1", VIDEO_ID, ZIP_KEY, 25, 7_340_032L, ZIP_EXPIRES_AT));

        assertEquals(ZIP_EXPIRES_AT, videos.findById(VIDEO_ID).orElseThrow().zipExpiresAt());
    }

    @Test
    void fails_the_video_with_the_error_code_and_the_attempts() {
        interactor.applyFailed("m-1", VIDEO_ID, "NOT_A_VIDEO", "sem stream de video", 3);

        Video video = videos.findById(VIDEO_ID).orElseThrow();
        assertEquals(VideoStatus.FAILED, video.status());
        assertEquals("NOT_A_VIDEO", video.errorCode());
        assertEquals(3, video.attempts());
        assertNull(video.zipKey());
    }

    @Test
    void the_same_message_delivered_twice_transitions_once() {
        applyProcessed("m-1", VIDEO_ID, ZIP_KEY, 25, 1L);
        applyProcessed("m-1", VIDEO_ID, "zips/outro/frames.zip", 99, 2L);

        Video video = videos.findById(VIDEO_ID).orElseThrow();
        assertEquals(ZIP_KEY, video.zipKey());
        assertEquals(25, video.frameCount());
    }

    @Test
    void a_processed_arriving_after_a_failed_does_not_resurrect_the_video() {
        interactor.applyFailed("m-1", VIDEO_ID, "DOWNLOAD_FAILED", "timeout", 3);
        applyProcessed("m-2", VIDEO_ID, ZIP_KEY, 25, 1L);

        Video video = videos.findById(VIDEO_ID).orElseThrow();
        assertEquals(VideoStatus.FAILED, video.status());
        assertEquals("DOWNLOAD_FAILED", video.errorCode());
        assertNull(video.zipKey());
    }

    @Test
    void a_failed_arriving_after_a_processed_does_not_undo_the_conclusion() {
        applyProcessed("m-1", VIDEO_ID, ZIP_KEY, 25, 1L);
        interactor.applyFailed("m-2", VIDEO_ID, "EXTRACTION_FAILED", "tentativas esgotadas", 3);

        Video video = videos.findById(VIDEO_ID).orElseThrow();
        assertEquals(VideoStatus.COMPLETED, video.status());
        assertNull(video.errorCode());
    }

    @Test
    void an_event_for_an_unknown_video_is_ignored_and_not_recorded() {
        UUID unknown = UUID.randomUUID();
        applyProcessed("m-9", unknown, ZIP_KEY, 25, 1L);

        assertEquals(false, inbox.alreadyHandled("m-9"));
    }

    private void applyProcessed(String messageId, UUID videoId, String zipKey,
                                int frameCount, long zipSizeBytes) {
        interactor.applyProcessed(new ApplyProcessingResultUseCase.Processed(
                messageId, videoId, zipKey, frameCount, zipSizeBytes, null));
    }
}
