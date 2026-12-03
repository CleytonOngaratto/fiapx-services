package br.com.fiap.fiapx.processing.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VideoProbeTest {

    @Test
    void frame_count_at_one_fps_is_the_floor_of_the_duration() {
        assertEquals(25, new VideoProbe(854, 480, 25.9, true).expectedFrameCount());
        assertEquals(90, new VideoProbe(1280, 720, 90.0, true).expectedFrameCount());
    }

    @Test
    void error_codes_classify_what_is_worth_retrying() {
        assertFalse(ProcessingErrorCode.NOT_A_VIDEO.retryable());
        assertFalse(ProcessingErrorCode.TOO_LONG.retryable());
        assertTrue(ProcessingErrorCode.DOWNLOAD_FAILED.retryable());
        assertTrue(ProcessingErrorCode.EXTRACTION_FAILED.retryable());
        assertTrue(ProcessingErrorCode.ARCHIVE_FAILED.retryable());
        assertTrue(ProcessingErrorCode.UPLOAD_FAILED.retryable());
    }

    @Test
    void processing_exception_exposes_code_and_cause() {
        Throwable cause = new IllegalStateException("raiz");
        ProcessingException error =
                new ProcessingException(ProcessingErrorCode.UPLOAD_FAILED, "falhou", cause);
        assertEquals(ProcessingErrorCode.UPLOAD_FAILED, error.errorCode());
        assertTrue(error.retryable());
        assertEquals(cause, error.getCause());
    }
}
