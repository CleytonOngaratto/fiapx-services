package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.fiap.fiapx.video.infrastructure.persistence.VideoProcessingAttemptJpaEntity;
import br.com.fiap.fiapx.video.usecase.port.out.ProcessingAttemptPort;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProcessingAttemptGatewayTest {

    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final UUID VIDEO_ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");

    private final EntityManager entityManager = mock(EntityManager.class);
    private final ProcessingAttemptGateway gateway =
            new ProcessingAttemptGateway(entityManager, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void records_a_started_attempt_stamped_with_the_clock() {
        gateway.record(ProcessingAttemptPort.Attempt.started(VIDEO_ID, "m-0"));

        VideoProcessingAttemptJpaEntity row = persisted();
        assertEquals(VIDEO_ID, row.getVideoId());
        assertEquals("m-0", row.getMessageId());
        assertEquals("STARTED", row.getEvent());
        assertNull(row.getErrorCode());
        assertEquals(NOW, row.getRecordedAt());
    }

    @Test
    void records_a_failed_attempt_with_its_error_code() {
        gateway.record(ProcessingAttemptPort.Attempt.failed(VIDEO_ID, "m-1", "NOT_A_VIDEO"));

        VideoProcessingAttemptJpaEntity row = persisted();
        assertEquals("FAILED", row.getEvent());
        assertEquals("NOT_A_VIDEO", row.getErrorCode());
    }

    // A trilha e append-only e o mesmo video tem varias linhas: id compartilhado colidiria na
    // chave primaria e a segunda tentativa morreria em vez de ser registrada.
    @Test
    void two_attempts_of_the_same_video_get_distinct_ids() {
        gateway.record(ProcessingAttemptPort.Attempt.started(VIDEO_ID, "m-0"));
        gateway.record(ProcessingAttemptPort.Attempt.started(VIDEO_ID, "m-1"));

        ArgumentCaptor<VideoProcessingAttemptJpaEntity> captor =
                ArgumentCaptor.forClass(VideoProcessingAttemptJpaEntity.class);
        verify(entityManager, org.mockito.Mockito.times(2)).persist(captor.capture());
        assertNotEquals(captor.getAllValues().get(0).getId(),
                captor.getAllValues().get(1).getId());
    }

    private VideoProcessingAttemptJpaEntity persisted() {
        ArgumentCaptor<VideoProcessingAttemptJpaEntity> captor =
                ArgumentCaptor.forClass(VideoProcessingAttemptJpaEntity.class);
        verify(entityManager).persist(captor.capture());
        return captor.getValue();
    }
}
