package br.com.fiap.fiapx.processing.domain.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import org.junit.jupiter.api.Test;

class SubmittedVideoValidatorTest {

    @Test
    void accepts_a_video_within_the_limit() {
        assertDoesNotThrow(() ->
                SubmittedVideoValidator.validate(new VideoProbe(854, 480, 25.0, true), 600));
    }

    @Test
    void rejects_a_file_without_video_stream() {
        ProcessingException error = assertThrows(ProcessingException.class, () ->
                SubmittedVideoValidator.validate(new VideoProbe(0, 0, 10.0, false), 600));
        assertEquals(ProcessingErrorCode.NOT_A_VIDEO, error.errorCode());
    }

    @Test
    void rejects_non_positive_duration() {
        ProcessingException error = assertThrows(ProcessingException.class, () ->
                SubmittedVideoValidator.validate(new VideoProbe(854, 480, 0.0, true), 600));
        assertEquals(ProcessingErrorCode.NOT_A_VIDEO, error.errorCode());
    }

    @Test
    void rejects_a_video_longer_than_the_limit() {
        ProcessingException error = assertThrows(ProcessingException.class, () ->
                SubmittedVideoValidator.validate(new VideoProbe(854, 480, 601.0, true), 600));
        assertEquals(ProcessingErrorCode.TOO_LONG, error.errorCode());
    }
}
