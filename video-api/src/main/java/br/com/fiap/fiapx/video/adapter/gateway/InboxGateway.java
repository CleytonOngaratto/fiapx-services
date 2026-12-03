package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.infrastructure.persistence.InboxJpaEntity;
import br.com.fiap.fiapx.video.usecase.port.out.InboxPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;

@ApplicationScoped
public class InboxGateway implements InboxPort {

    private final EntityManager entityManager;
    private final Clock clock;

    public InboxGateway(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    public boolean alreadyHandled(String messageId) {
        return entityManager.find(InboxJpaEntity.class, messageId) != null;
    }

    @Override
    public void record(String messageId) {
        entityManager.persist(new InboxJpaEntity(messageId, Instant.now(clock)));
    }
}
