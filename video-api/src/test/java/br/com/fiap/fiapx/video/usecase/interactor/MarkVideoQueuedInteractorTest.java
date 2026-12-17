package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarkVideoQueuedInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-03T12:00:05Z");

    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final MarkVideoQueuedInteractor interactor =
            new MarkVideoQueuedInteractor(videos, Clock.fixed(LATER, ZoneOffset.UTC));

    @Test
    void moves_a_received_video_to_queued() {
        UUID videoId = given(VideoStatus.RECEIVED);

        interactor.markQueued(videoId);

        Video video = videos.findById(videoId).orElseThrow();
        assertEquals(VideoStatus.QUEUED, video.status());
        assertEquals(LATER, video.updatedAt());
    }

    @Test
    void a_second_relay_pass_leaves_the_video_where_it_is() {
        UUID videoId = given(VideoStatus.RECEIVED);
        interactor.markQueued(videoId);

        interactor.markQueued(videoId);

        assertEquals(VideoStatus.QUEUED, videos.findById(videoId).orElseThrow().status());
    }

    @Test
    void a_video_already_completed_is_not_dragged_back_to_the_queue() {
        UUID videoId = given(VideoStatus.COMPLETED);

        interactor.markQueued(videoId);

        assertEquals(VideoStatus.COMPLETED, videos.findById(videoId).orElseThrow().status());
    }

    @Test
    void an_unknown_video_is_ignored() {
        interactor.markQueued(UUID.randomUUID());
    }

    private UUID given(VideoStatus status) {
        UUID videoId = UUID.randomUUID();
        Video video = Video.awaitingUpload(videoId, "rm368677", "a.mp4", "video/mp4",
                "videos/rm368677/%s/source.mp4".formatted(videoId), NOW);
        Video target = switch (status) {
            case RECEIVED -> video.uploadCompleted(NOW);
            case COMPLETED -> video.uploadCompleted(NOW).queued(NOW).processed("zips/a.zip", 1, 1L, null, NOW);
            default -> video;
        };
        return videos.save(target).id();
    }
}
