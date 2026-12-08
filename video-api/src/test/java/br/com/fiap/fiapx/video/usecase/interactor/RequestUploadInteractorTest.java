package br.com.fiap.fiapx.video.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.usecase.port.in.RequestUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RequestUploadInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    private final ObjectStoragePort storage = mock(ObjectStoragePort.class);
    private final InMemoryVideoRepository videos = new InMemoryVideoRepository();
    private final InMemoryUploadRequests uploads = new InMemoryUploadRequests();
    private final RequestUploadInteractor interactor =
            new RequestUploadInteractor(storage, videos, uploads, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void presigns_a_key_scoped_by_owner_and_a_fresh_video_id() {
        when(storage.presignUpload(any(), eq("video/mp4")))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://localhost:9090/signed", 900));

        RequestUploadUseCase.UploadTicket ticket = interactor.execute(
                new RequestUploadUseCase.Command("rm368677", "palestra.mp4", "video/mp4", null));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(storage).presignUpload(key.capture(), eq("video/mp4"));

        assertEquals("videos/rm368677/%s/source.mp4".formatted(ticket.videoId()), key.getValue());
        assertEquals(key.getValue(), ticket.objectKey());
        assertEquals("http://localhost:9090/signed", ticket.uploadUrl());
        assertEquals(900, ticket.expiresInSeconds());
    }

    @Test
    void persists_the_row_awaiting_the_upload() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://x/signed", 900));

        RequestUploadUseCase.UploadTicket ticket = interactor.execute(
                new RequestUploadUseCase.Command("rm368677", "palestra.mp4", "video/mp4", null));

        Video saved = videos.findById(ticket.videoId()).orElseThrow();
        assertEquals(VideoStatus.AWAITING_UPLOAD, saved.status());
        assertEquals("rm368677", saved.ownerId());
        assertEquals("palestra.mp4", saved.filename());
        assertEquals(ticket.objectKey(), saved.sourceKey());
        assertEquals(NOW, saved.createdAt());
        assertEquals(0, saved.attempts());
    }

    @Test
    void gives_a_different_video_id_to_each_request() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://x/signed", 900));

        var first = interactor.execute(new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", null));
        var second = interactor.execute(new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", null));

        assertNotEquals(first.videoId(), second.videoId());
        assertEquals(2, videos.findByOwner("rm1").size());
    }

    @Test
    void the_same_idempotency_key_gives_back_the_same_video_instead_of_a_second_one() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://x/signed", 900));

        var first = interactor.execute(
                new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", "chave-1"));
        var retry = interactor.execute(
                new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", "chave-1"));

        assertEquals(first.videoId(), retry.videoId());
        assertEquals(first.objectKey(), retry.objectKey());
        assertEquals(1, videos.findByOwner("rm1").size());
        assertEquals(1, uploads.size());
    }

    @Test
    void the_same_key_from_another_owner_is_a_different_upload() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://x/signed", 900));

        var mine = interactor.execute(
                new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", "chave-1"));
        var theirs = interactor.execute(
                new RequestUploadUseCase.Command("rm2", "a.mp4", "video/mp4", "chave-1"));

        assertNotEquals(mine.videoId(), theirs.videoId());
    }

    @Test
    void a_blank_idempotency_key_is_treated_as_absent() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://x/signed", 900));

        var first = interactor.execute(
                new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", "   "));
        var second = interactor.execute(
                new RequestUploadUseCase.Command("rm1", "a.mp4", "video/mp4", "   "));

        assertNotEquals(first.videoId(), second.videoId());
        assertEquals(0, uploads.size());
    }

    @Test
    void rejects_unsupported_format_without_touching_the_storage() {
        assertThrows(
                IllegalArgumentException.class,
                () -> interactor.execute(
                        new RequestUploadUseCase.Command("rm368677", "documento.pdf", "application/pdf", null)));
        verifyNoInteractions(storage);
        assertTrue(videos.findByOwner("rm368677").isEmpty());
    }
}
