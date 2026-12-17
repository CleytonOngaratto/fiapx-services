package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import br.com.fiap.fiapx.video.domain.entity.ZipNotAvailableException;
import br.com.fiap.fiapx.video.domain.entity.ZipNotReadyException;
import br.com.fiap.fiapx.video.usecase.port.in.GetZipDownloadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GetZipDownloadInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final String ZIP_KEY = "zips/rm368677/frames.zip";

    private final ObjectStoragePort storage = mock(ObjectStoragePort.class);
    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final GetZipDownloadInteractor interactor = new GetZipDownloadInteractor(videos, storage);

    @Test
    void signs_the_url_of_a_completed_video() {
        UUID videoId = givenCompleted();
        when(storage.zipExists(ZIP_KEY)).thenReturn(true);
        when(storage.presignZipDownload(ZIP_KEY))
                .thenReturn(new ObjectStoragePort.PresignedDownload("http://localhost:9090/zip", 300));

        GetZipDownloadUseCase.DownloadTicket ticket = interactor.execute(videoId, "rm368677");

        assertEquals("http://localhost:9090/zip", ticket.url());
        assertEquals(300, ticket.expiresInSeconds());
    }

    @Test
    void refuses_the_zip_of_another_owner_without_signing_anything() {
        UUID videoId = givenCompleted();

        assertThrows(VideoAccessDeniedException.class, () -> interactor.execute(videoId, "rm999999"));
        verify(storage, never()).presignZipDownload(any());
    }

    @Test
    void refuses_an_unknown_video() {
        assertThrows(VideoNotFoundException.class,
                () -> interactor.execute(UUID.randomUUID(), "rm368677"));
    }

    @Test
    void refuses_a_video_still_in_the_queue() {
        UUID videoId = givenQueued();

        assertThrows(ZipNotReadyException.class, () -> interactor.execute(videoId, "rm368677"));
        verify(storage, never()).presignZipDownload(any());
    }

    @Test
    void reports_the_zip_as_gone_when_the_lifecycle_already_deleted_it() {
        UUID videoId = givenCompleted();
        when(storage.zipExists(ZIP_KEY)).thenReturn(false);

        assertThrows(ZipNotAvailableException.class, () -> interactor.execute(videoId, "rm368677"));
        verify(storage, never()).presignZipDownload(any());
    }

    private UUID givenQueued() {
        UUID videoId = UUID.randomUUID();
        videos.save(Video.awaitingUpload(videoId, "rm368677", "a.mp4", "video/mp4",
                        "videos/rm368677/%s/source.mp4".formatted(videoId), NOW)
                .uploadCompleted(NOW)
                .queued(NOW));
        return videoId;
    }

    private UUID givenCompleted() {
        UUID videoId = givenQueued();
        videos.save(videos.findById(videoId).orElseThrow().processed(ZIP_KEY, 25, 1024L, null, NOW));
        return videoId;
    }
}
