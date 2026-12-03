package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxJpaEntity;
import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxStatus;
import br.com.fiap.fiapx.video.usecase.port.out.OutboxPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class OutboxGateway implements OutboxPort {

    private final EntityManager entityManager;
    private final Clock clock;

    public OutboxGateway(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    public void enqueue(UUID aggregateId, String routingKey, String payload) {
        entityManager.persist(OutboxJpaEntity.builder()
                .id(UUID.randomUUID())
                .aggregateId(aggregateId)
                .routingKey(routingKey)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .attempts(0)
                .createdAt(Instant.now(clock))
                .build());
    }
}
