package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.usecase.port.in.ListVideosUseCase.Listed;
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

        List<Listed> owned = interactor.listOwnedBy("rm368677");

        assertEquals(List.of(newer.id(), older.id()),
                owned.stream().map(listed -> listed.video().id()).toList());
    }

    // O progresso vem nulo ate o Redis existir, e isso NAO e defeito: o campo e best-effort e
    // decorativo, e e o status que a SPA le para saber onde o video esta.
    @Test
    void reports_no_progress_while_nothing_publishes_it() {
        save("rm368677", Instant.parse("2026-12-03T12:00:00Z"));

        Listed listed = interactor.listOwnedBy("rm368677").getFirst();

        assertNull(listed.framesDone());
        assertNull(listed.framesTotal());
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
