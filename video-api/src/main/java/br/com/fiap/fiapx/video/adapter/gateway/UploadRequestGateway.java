package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.infrastructure.persistence.UploadRequestJpaEntity;
import br.com.fiap.fiapx.video.usecase.port.out.UploadRequestPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class UploadRequestGateway implements UploadRequestPort {

    private static final String BY_OWNER_AND_KEY = """
            select u from UploadRequestJpaEntity u
             where u.ownerId = :owner
               and u.idempotencyKey = :key
            """;

    private final EntityManager entityManager;
    private final Clock clock;

    public UploadRequestGateway(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    public Optional<UUID> videoIdFor(String ownerId, String idempotencyKey) {
        return entityManager.createQuery(BY_OWNER_AND_KEY, UploadRequestJpaEntity.class)
                .setParameter("owner", ownerId)
                .setParameter("key", idempotencyKey)
                .getResultStream()
                .findFirst()
                .map(UploadRequestJpaEntity::getVideoId);
    }

    @Override
    public void remember(String ownerId, String idempotencyKey, UUID videoId) {
        entityManager.persist(UploadRequestJpaEntity.builder()
                .id(UUID.randomUUID())
                .ownerId(ownerId)
                .idempotencyKey(idempotencyKey)
                .videoId(videoId)
                .createdAt(Instant.now(clock))
                .build());
        entityManager.flush();
    }
}
