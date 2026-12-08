package br.com.fiap.fiapx.identity.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.infrastructure.persistence.AppUserJpaEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class UserRepositoryGatewayTest {

    private static final User USER = new User(UUID.randomUUID(), "rm368677", "aluno@fiap.com.br",
            "$2a$10$hash", Instant.parse("2026-12-07T15:00:00Z"));

    private final EntityManager entityManager = mock(EntityManager.class);
    private final UserRepositoryGateway gateway = new UserRepositoryGateway(entityManager);

    @Test
    void persists_and_flushes_so_the_unique_index_speaks_inside_the_transaction() {
        assertEquals(USER, gateway.save(USER));

        ArgumentCaptor<AppUserJpaEntity> persisted = ArgumentCaptor.forClass(AppUserJpaEntity.class);
        InOrder order = inOrder(entityManager);
        order.verify(entityManager).persist(persisted.capture());
        order.verify(entityManager).flush();

        assertEquals("rm368677", persisted.getValue().getUsername());
        assertEquals("$2a$10$hash", persisted.getValue().getPasswordHash());
    }

    @Test
    void looks_the_user_up_by_a_bound_parameter() {
        TypedQuery<AppUserJpaEntity> query = stubbedQuery(
                Stream.of(AppUserJpaEntity.builder()
                        .id(USER.id())
                        .username(USER.username())
                        .email(USER.email())
                        .passwordHash(USER.passwordHash())
                        .createdAt(USER.createdAt())
                        .build()));

        assertEquals(Optional.of(USER), gateway.findByUsername("rm368677"));
        org.mockito.Mockito.verify(query).setParameter("username", "rm368677");
    }

    @Test
    void returns_empty_when_nobody_answers_to_that_username() {
        stubbedQuery(Stream.empty());

        assertTrue(gateway.findByUsername("rm000000").isEmpty());
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<AppUserJpaEntity> stubbedQuery(Stream<AppUserJpaEntity> rows) {
        TypedQuery<AppUserJpaEntity> query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(AppUserJpaEntity.class))).thenReturn(query);
        when(query.setParameter(anyString(), eq("rm368677"))).thenReturn(query);
        when(query.setParameter(anyString(), eq("rm000000"))).thenReturn(query);
        when(query.getResultStream()).thenReturn(rows);
        return query;
    }
}
