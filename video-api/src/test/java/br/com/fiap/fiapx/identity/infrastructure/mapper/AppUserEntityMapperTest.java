package br.com.fiap.fiapx.identity.infrastructure.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.fiap.fiapx.identity.domain.entity.User;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AppUserEntityMapperTest {

    @Test
    void survives_a_round_trip_through_the_entity() {
        User user = new User(UUID.randomUUID(), "rm368677", "aluno@fiap.com.br",
                "$2a$10$hash", Instant.parse("2026-12-07T15:00:00Z"));

        assertEquals(user, AppUserEntityMapper.toDomain(AppUserEntityMapper.toEntity(user)));
    }
}
