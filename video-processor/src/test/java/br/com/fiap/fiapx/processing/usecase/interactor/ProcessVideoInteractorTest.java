package br.com.fiap.fiapx.processing.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import br.com.fiap.fiapx.processing.usecase.port.out.ArchiverPort;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import br.com.fiap.fiapx.processing.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.processing.usecase.port.out.WorkspacePort;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

class ProcessVideoInteractorTest {

    private static final ProcessVideoUseCase.Command COMMAND =
            new ProcessVideoUseCase.Command("v1", "rm368677", "videos/rm368677/v1/source.mp4");
    private static final String ZIP_KEY = "zips/rm368677/v1/frames.zip";
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-14T00:00:00Z");

    private ObjectStoragePort storage;
    private FrameExtractorPort extractor;
    private ArchiverPort archiver;
    private WorkspacePort workspace;
    private ProcessVideoInteractor interactor;

    @TempDir
    Path root;

    @BeforeEach
    void setUp() {
        storage = Mockito.mock(ObjectStoragePort.class);
        extractor = Mockito.mock(FrameExtractorPort.class);
        archiver = Mockito.mock(ArchiverPort.class);
        workspace = Mockito.mock(WorkspacePort.class);
        when(workspace.create(anyString())).thenReturn(root);
        when(storage.describe(anyString())).thenReturn(Optional.empty());
        interactor = new ProcessVideoInteractor(storage, extractor, archiver, workspace, 600);
    }

    @Test
    void processes_a_video_end_to_end() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        when(extractor.extractFrames(any(), any())).thenReturn(25);
        when(archiver.archive(any(), any())).thenReturn(10_000L);
        when(storage.upload(any(), eq(ZIP_KEY), anyString(), anyInt())).thenReturn(EXPIRES_AT);

        ProcessVideoUseCase.Result result = interactor.process(COMMAND);

        assertEquals(ZIP_KEY, result.zipKey());
        assertEquals(EXPIRES_AT, result.zipExpiresAt());
        assertEquals(25, result.frameCount());
        assertEquals(10_000L, result.zipSizeBytes());
        assertFalse(result.alreadyProcessed());
        verify(storage).upload(any(), eq(ZIP_KEY), eq("application/zip"), eq(25));
        verify(workspace).discard(root);
    }

    @Test
    void skips_the_work_when_the_zip_already_exists() {
        when(storage.describe(ZIP_KEY)).thenReturn(Optional.of(
                new ObjectStoragePort.StoredArchive(25, 4_096L, EXPIRES_AT)));

        ProcessVideoUseCase.Result result = interactor.process(COMMAND);

        assertTrue(result.alreadyProcessed());
        assertEquals(25, result.frameCount());
        assertEquals(4_096L, result.zipSizeBytes());
        assertEquals(EXPIRES_AT, result.zipExpiresAt());
        verify(extractor, never()).probe(any());
        verify(workspace, never()).create(anyString());
    }

    @Test
    void reports_no_frames_when_the_stored_zip_carries_no_count() {
        when(storage.describe(ZIP_KEY)).thenReturn(Optional.of(
                new ObjectStoragePort.StoredArchive(0, 4_096L, null)));

        ProcessVideoUseCase.Result result = interactor.process(COMMAND);

        assertTrue(result.alreadyProcessed());
        assertEquals(0, result.frameCount());
    }

    @Test
    void maps_an_unexpected_download_error_to_a_retryable_failure() {
        doThrow(new IllegalStateException("rede caiu")).when(storage).download(anyString(), any());

        ProcessingException error = assertThrows(ProcessingException.class,
                () -> interactor.process(COMMAND));

        assertEquals(ProcessingErrorCode.DOWNLOAD_FAILED, error.errorCode());
        assertTrue(error.retryable());
        verify(workspace).discard(root);
    }

    @Test
    void maps_an_unexpected_upload_error_to_a_retryable_failure() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        when(extractor.extractFrames(any(), any())).thenReturn(25);
        when(archiver.archive(any(), any())).thenReturn(10_000L);
        doThrow(new IllegalStateException("s3 fora"))
                .when(storage).upload(any(), anyString(), anyString(), anyInt());

        ProcessingException error = assertThrows(ProcessingException.class,
                () -> interactor.process(COMMAND));

        assertEquals(ProcessingErrorCode.UPLOAD_FAILED, error.errorCode());
    }

    @Test
    void does_not_rewrap_a_download_failure_the_gateway_already_classified() {
        doThrow(new ProcessingException(ProcessingErrorCode.DOWNLOAD_FAILED, "404 no bucket"))
                .when(storage).download(anyString(), any());

        ProcessingException error = assertThrows(ProcessingException.class,
                () -> interactor.process(COMMAND));

        assertEquals("404 no bucket", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void does_not_rewrap_an_upload_failure_the_gateway_already_classified() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        when(extractor.extractFrames(any(), any())).thenReturn(25);
        when(archiver.archive(any(), any())).thenReturn(10_000L);
        doThrow(new ProcessingException(ProcessingErrorCode.UPLOAD_FAILED, "bucket cheio"))
                .when(storage).upload(any(), anyString(), anyString(), anyInt());

        ProcessingException error = assertThrows(ProcessingException.class,
                () -> interactor.process(COMMAND));

        assertEquals("bucket cheio", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void propagates_a_validation_failure_without_rewrapping_it() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(0, 0, 0.0, false));

        ProcessingException error = assertThrows(ProcessingException.class,
                () -> interactor.process(COMMAND));

        assertEquals(ProcessingErrorCode.NOT_A_VIDEO, error.errorCode());
        verify(archiver, never()).archive(any(), any());
        verify(workspace).discard(root);
    }

    @Test
    void cleans_the_workspace_even_when_extraction_blows_up() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        doThrow(new ProcessingException(ProcessingErrorCode.EXTRACTION_FAILED, "boom"))
                .when(extractor).extractFrames(any(), any());

        assertThrows(ProcessingException.class, () -> interactor.process(COMMAND));

        verify(workspace).discard(root);
    }
}
