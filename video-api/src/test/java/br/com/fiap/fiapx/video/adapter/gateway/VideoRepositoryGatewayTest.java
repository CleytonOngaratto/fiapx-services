package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.infrastructure.persistence.VideoJpaEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class VideoRepositoryGatewayTest {

    private static final UUID VIDEO_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");
    private static final Video AWAITING = Video.awaitingUpload(
            VIDEO_ID, "rm368677", "aula.mp4", "video/mp4", "videos/aula.mp4", NOW);

    private final EntityManager entityManager = mock(EntityManager.class);
    private final VideoRepositoryGateway gateway = new VideoRepositoryGateway(entityManager);

    @Test
    void persists_a_video_it_has_never_seen_and_flushes_before_mapping_back() {
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID)).thenReturn(null);

        assertEquals(AWAITING, gateway.save(AWAITING));

        ArgumentCaptor<VideoJpaEntity> persisted = ArgumentCaptor.forClass(VideoJpaEntity.class);
        InOrder order = inOrder(entityManager);
        order.verify(entityManager).persist(persisted.capture());
        order.verify(entityManager).flush();

        assertEquals("videos/aula.mp4", persisted.getValue().getSourceKey());
        assertEquals(VideoStatus.AWAITING_UPLOAD, persisted.getValue().getStatus());
    }

    @Test
    void mutates_the_managed_row_instead_of_persisting_a_second_one() {
        VideoJpaEntity managed = managedEntity(7L);
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID)).thenReturn(managed);

        gateway.save(AWAITING.uploadCompleted(NOW));

        verify(entityManager, never()).persist(managed);
        verify(entityManager).flush();
        assertEquals(VideoStatus.RECEIVED, managed.getStatus());
    }

    @Test
    void keeps_the_version_of_the_managed_row_so_the_optimistic_lock_stays_armed() {
        VideoJpaEntity managed = managedEntity(7L);
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID)).thenReturn(managed);

        assertEquals(7L, gateway.save(AWAITING.uploadCompleted(NOW)).version());
    }

    @Test
    void finds_a_video_by_id_without_taking_any_lock() {
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID)).thenReturn(managedEntity(0L));

        assertEquals(VIDEO_ID, gateway.findById(VIDEO_ID).orElseThrow().id());
        verify(entityManager, never()).find(VideoJpaEntity.class, VIDEO_ID,
                LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void returns_empty_when_the_id_matches_no_row() {
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID)).thenReturn(null);

        assertTrue(gateway.findById(VIDEO_ID).isEmpty());
    }

    @Test
    void takes_a_pessimistic_write_lock_when_reading_for_update() {
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(managedEntity(3L));

        assertEquals(VIDEO_ID, gateway.findForUpdate(VIDEO_ID).orElseThrow().id());
    }

    @Test
    void returns_empty_from_find_for_update_when_the_row_is_gone() {
        when(entityManager.find(VideoJpaEntity.class, VIDEO_ID, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(null);

        assertTrue(gateway.findForUpdate(VIDEO_ID).isEmpty());
    }

    @Test
    void lists_the_owner_videos_through_a_bound_parameter() {
        TypedQuery<VideoJpaEntity> query = stubbedQuery(List.of(managedEntity(0L)));

        assertEquals(List.of(VIDEO_ID), gateway.findByOwner("rm368677").stream().map(Video::id).toList());
        verify(query).setParameter("owner", "rm368677");
    }

    @Test
    void lists_nothing_for_an_owner_with_no_videos() {
        stubbedQuery(List.of());

        assertEquals(List.of(), gateway.findByOwner("rm000000"));
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<VideoJpaEntity> stubbedQuery(List<VideoJpaEntity> rows) {
        TypedQuery<VideoJpaEntity> query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(VideoJpaEntity.class))).thenReturn(query);
        when(query.setParameter(anyString(), eq("rm368677"))).thenReturn(query);
        when(query.setParameter(anyString(), eq("rm000000"))).thenReturn(query);
        when(query.getResultList()).thenReturn(rows);
        return query;
    }

    private static VideoJpaEntity managedEntity(long version) {
        VideoJpaEntity entity = VideoJpaEntity.builder()
                .id(VIDEO_ID)
                .ownerId("rm368677")
                .filename("aula.mp4")
                .contentType("video/mp4")
                .sourceKey("videos/aula.mp4")
                .status(VideoStatus.AWAITING_UPLOAD)
                .attempts(0)
                .createdAt(NOW)
                .updatedAt(NOW)
                .build();
        entity.setVersion(version);
        return entity;
    }
}
