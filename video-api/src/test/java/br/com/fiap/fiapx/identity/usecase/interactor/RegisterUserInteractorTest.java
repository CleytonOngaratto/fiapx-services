package br.com.fiap.fiapx.identity.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.domain.entity.UsernameAlreadyTakenException;
import br.com.fiap.fiapx.identity.usecase.port.in.RegisterUserUseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RegisterUserInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-07T15:00:00Z");

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final RegisterUserInteractor interactor = new RegisterUserInteractor(
            users, new ReversingPasswordHasher(), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void stores_the_user_with_a_hash_instead_of_the_password() {
        User created = interactor.execute(
                new RegisterUserUseCase.Command("rm368677", "aluno@fiap.com.br", "segredo123"));

        assertNotNull(created.id());
        assertEquals("rm368677", created.username());
        assertEquals("aluno@fiap.com.br", created.email());
        assertEquals(NOW, created.createdAt());
        assertNotEquals("segredo123", created.passwordHash());
        assertEquals("321oderges", created.passwordHash());
    }

    @Test
    void refuses_a_username_already_taken() {
        interactor.execute(
                new RegisterUserUseCase.Command("rm368677", "aluno@fiap.com.br", "segredo123"));

        assertThrows(UsernameAlreadyTakenException.class, () -> interactor.execute(
                new RegisterUserUseCase.Command("rm368677", "outro@fiap.com.br", "outrasenha1")));
    }
}
