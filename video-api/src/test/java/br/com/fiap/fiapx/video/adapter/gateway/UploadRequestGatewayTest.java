package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.infrastructure.persistence.UploadRequestJpaEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class UploadRequestGatewayTest {

    private static final UUID VIDEO_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final String OWNER = "rm368677";
    private static final String KEY = "idem-001";

    private final EntityManager entityManager = mock(EntityManager.class);
    private final UploadRequestGateway gateway =
            new UploadRequestGateway(entityManager, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void replays_the_video_id_of_a_key_this_owner_already_used() {
        TypedQuery<UploadRequestJpaEntity> query = stubbedQuery(Stream.of(row()));

        assertEquals(Optional.of(VIDEO_ID), gateway.videoIdFor(OWNER, KEY));
        verify(query).setParameter("owner", OWNER);
        verify(query).setParameter("key", KEY);
    }

    @Test
    void returns_empty_when_the_key_is_new_to_this_owner() {
        stubbedQuery(Stream.empty());

        assertTrue(gateway.videoIdFor(OWNER, KEY).isEmpty());
    }

    @Test
    void remembers_the_key_and_flushes_so_the_unique_index_speaks_inside_the_transaction() {
        gateway.remember(OWNER, KEY, VIDEO_ID);

        ArgumentCaptor<UploadRequestJpaEntity> persisted =
                ArgumentCaptor.forClass(UploadRequestJpaEntity.class);
        InOrder order = inOrder(entityManager);
        order.verify(entityManager).persist(persisted.capture());
        order.verify(entityManager).flush();

        assertEquals(OWNER, persisted.getValue().getOwnerId());
        assertEquals(KEY, persisted.getValue().getIdempotencyKey());
        assertEquals(VIDEO_ID, persisted.getValue().getVideoId());
        assertEquals(NOW, persisted.getValue().getCreatedAt());
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<UploadRequestJpaEntity> stubbedQuery(Stream<UploadRequestJpaEntity> rows) {
        TypedQuery<UploadRequestJpaEntity> query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(UploadRequestJpaEntity.class)))
                .thenReturn(query);
        when(query.setParameter(anyString(), eq(OWNER))).thenReturn(query);
        when(query.setParameter(anyString(), eq(KEY))).thenReturn(query);
        when(query.getResultStream()).thenReturn(rows);
        return query;
    }

    private static UploadRequestJpaEntity row() {
        return UploadRequestJpaEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(OWNER)
                .idempotencyKey(KEY)
                .videoId(VIDEO_ID)
                .createdAt(NOW)
                .build();
    }
}
