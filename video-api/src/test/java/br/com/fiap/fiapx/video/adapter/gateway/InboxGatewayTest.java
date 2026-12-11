package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.infrastructure.persistence.InboxJpaEntity;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class InboxGatewayTest {

    private static final String MESSAGE_ID = "c0ffee00-0000-4000-8000-000000000001";
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private final EntityManager entityManager = mock(EntityManager.class);
    private final InboxGateway gateway =
            new InboxGateway(entityManager, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void reports_a_message_as_handled_once_its_row_exists() {
        when(entityManager.find(InboxJpaEntity.class, MESSAGE_ID))
                .thenReturn(new InboxJpaEntity(MESSAGE_ID, NOW));

        assertTrue(gateway.alreadyHandled(MESSAGE_ID));
    }

    @Test
    void reports_an_unseen_message_as_not_handled() {
        when(entityManager.find(InboxJpaEntity.class, MESSAGE_ID)).thenReturn(null);

        assertFalse(gateway.alreadyHandled(MESSAGE_ID));
    }

    @Test
    void records_the_message_id_stamped_with_the_clock() {
        gateway.record(MESSAGE_ID);

        ArgumentCaptor<InboxJpaEntity> row = ArgumentCaptor.forClass(InboxJpaEntity.class);
        verify(entityManager).persist(row.capture());

        assertEquals(MESSAGE_ID, row.getValue().getMessageId());
        assertEquals(NOW, row.getValue().getReceivedAt());
    }
}
