package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.infrastructure.persistence.VideoProcessingAttemptJpaEntity;
import br.com.fiap.fiapx.video.usecase.port.out.ProcessingAttemptPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class ProcessingAttemptGateway implements ProcessingAttemptPort {

    private final EntityManager entityManager;
    private final Clock clock;

    public ProcessingAttemptGateway(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Override
    public void record(Attempt attempt) {
        entityManager.persist(new VideoProcessingAttemptJpaEntity(
                UUID.randomUUID(),
                attempt.videoId(),
                attempt.messageId(),
                attempt.event().name(),
                attempt.errorCode(),
                Instant.now(clock)));
    }
}
