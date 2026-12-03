package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListVideosInteractorTest {

    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final ListVideosInteractor interactor = new ListVideosInteractor(videos);

    @Test
    void returns_only_the_videos_of_the_asking_owner_newest_first() {
        Video older = save("rm368677", Instant.parse("2026-12-03T12:00:00Z"));
        Video newer = save("rm368677", Instant.parse("2026-12-03T12:05:00Z"));
        save("rm999999", Instant.parse("2026-12-03T12:10:00Z"));

        List<Video> owned = interactor.listOwnedBy("rm368677");

        assertEquals(List.of(newer.id(), older.id()), owned.stream().map(Video::id).toList());
    }

    @Test
    void returns_empty_for_an_owner_without_videos() {
        assertTrue(interactor.listOwnedBy("rm000000").isEmpty());
    }

    private Video save(String ownerId, Instant createdAt) {
        UUID videoId = UUID.randomUUID();
        return videos.save(Video.awaitingUpload(videoId, ownerId, "a.mp4", "video/mp4",
                "videos/%s/%s/source.mp4".formatted(ownerId, videoId), createdAt));
    }
}
