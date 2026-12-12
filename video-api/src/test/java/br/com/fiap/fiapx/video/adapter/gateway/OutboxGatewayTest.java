package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxJpaEntity;
import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxStatus;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxGatewayTest {

    private static final UUID AGGREGATE_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private final EntityManager entityManager = mock(EntityManager.class);
    private final OutboxGateway gateway =
            new OutboxGateway(entityManager, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void enqueues_the_row_the_relay_will_pick_up() {
        gateway.enqueue(AGGREGATE_ID, "video.submitted", "{\"videoId\":\"x\"}");

        OutboxJpaEntity row = persistedRow();
        assertEquals(AGGREGATE_ID, row.getAggregateId());
        assertEquals("video.submitted", row.getRoutingKey());
        assertEquals("{\"videoId\":\"x\"}", row.getPayload());
        assertEquals(NOW, row.getCreatedAt());
    }

    @Test
    void starts_pending_with_no_attempts_and_no_sent_at() {
        gateway.enqueue(AGGREGATE_ID, "video.submitted", "{}");

        OutboxJpaEntity row = persistedRow();
        assertEquals(OutboxStatus.PENDING, row.getStatus());
        assertEquals(0, row.getAttempts());
        assertNull(row.getSentAt());
    }

    @Test
    void gives_every_enqueue_its_own_identity_so_two_events_never_collide() {
        gateway.enqueue(AGGREGATE_ID, "video.submitted", "{}");
        gateway.enqueue(AGGREGATE_ID, "video.submitted", "{}");

        ArgumentCaptor<OutboxJpaEntity> rows = ArgumentCaptor.forClass(OutboxJpaEntity.class);
        verify(entityManager, times(2)).persist(rows.capture());

        assertNotEquals(rows.getAllValues().get(0).getId(), rows.getAllValues().get(1).getId());
    }

    private OutboxJpaEntity persistedRow() {
        ArgumentCaptor<OutboxJpaEntity> row = ArgumentCaptor.forClass(OutboxJpaEntity.class);
        verify(entityManager).persist(row.capture());
        return row.getValue();
    }
}
