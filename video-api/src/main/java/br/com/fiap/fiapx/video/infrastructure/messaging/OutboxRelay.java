package br.com.fiap.fiapx.video.infrastructure.messaging;

import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxJpaEntity;
import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxStatus;
import br.com.fiap.fiapx.video.usecase.port.in.MarkVideoQueuedUseCase;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class OutboxRelay {

    private static final Logger LOG = Logger.getLogger(OutboxRelay.class);

    private static final String PENDING_BATCH = """
            select * from outbox_message
             where status = 'PENDING'
             order by created_at
             limit ?
               for update skip locked
            """;

    @Inject
    EntityManager entityManager;

    @Inject
    EventPublisher publisher;

    @Inject
    MarkVideoQueuedUseCase markQueued;

    @Inject
    Clock clock;

    @ConfigProperty(name = "fiapx.outbox.batch-size")
    int batchSize;

    @Scheduled(every = "{fiapx.outbox.poll-interval}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    public void drain() {
        List<OutboxJpaEntity> pending = pendingBatch();
        if (pending.isEmpty()) {
            return;
        }

        pending.forEach(message -> publisher.publish(message.getRoutingKey(), message.getPayload()));
        publisher.awaitConfirms();

        Instant now = Instant.now(clock);
        pending.forEach(message -> {
            message.setStatus(OutboxStatus.SENT);
            message.setSentAt(now);
            message.setAttempts(message.getAttempts() + 1);
            if (MessagingTopology.SUBMITTED_KEY.equals(message.getRoutingKey())) {
                markQueued.markQueued(message.getAggregateId());
            }
        });
        LOG.debugf("relay publicou %d mensagens", pending.size());
    }

    // `for update skip locked` e o que permite mais de uma replica da API relaiando ao mesmo
    // tempo sem que as duas publiquem a mesma linha: quem nao conseguiu o lock simplesmente
    // nao ve a linha, em vez de esperar por ela.
    @SuppressWarnings("unchecked")
    private List<OutboxJpaEntity> pendingBatch() {
        return entityManager.createNativeQuery(PENDING_BATCH, OutboxJpaEntity.class)
                .setParameter(1, batchSize)
                .getResultList();
    }
}
