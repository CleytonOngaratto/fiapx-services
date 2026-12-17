package br.com.fiap.fiapx.video.infrastructure.wiring;

import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxJpaEntity;
import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxStatus;
import br.com.fiap.fiapx.video.usecase.port.in.CompleteUploadUseCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class TransactionProbe {

    public static class DeliberateFailure extends RuntimeException {
        DeliberateFailure() {
            super("falha injetada depois da transicao e do enqueue");
        }
    }

    public record OutboxRow(OutboxStatus status, int attempts) {}

    @Inject
    CompleteUploadUseCase completeUpload;

    @Inject
    EntityManager entityManager;

    // Excecao em vez de setRollbackOnly: o rollback por excecao propaga de forma deterministica,
    // enquanto marcar rollback-only e retornar normalmente faz o commit do interceptor lancar
    // RollbackException, e o teste passaria a afirmar o tipo de excecao do container.
    @Transactional
    public void completeThenFail(UUID videoId, String ownerId) {
        completeUpload.complete(videoId, ownerId, ownerId + "@fiapx.local");
        throw new DeliberateFailure();
    }

    @Transactional
    public List<OutboxRow> outboxRowsFor(UUID aggregateId) {
        return entityManager.createQuery(
                        "select o from OutboxJpaEntity o where o.aggregateId = :id",
                        OutboxJpaEntity.class)
                .setParameter("id", aggregateId)
                .getResultList()
                .stream()
                .map(row -> new OutboxRow(row.getStatus(), row.getAttempts()))
                .toList();
    }
}
