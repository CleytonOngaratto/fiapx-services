package br.com.fiap.fiapx.identity.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.fiap.fiapx.identity.domain.entity.InvalidCredentialsException;
import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.usecase.port.in.AuthenticateUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.out.TokenIssuerPort;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthenticateUserInteractorTest {

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final ReversingPasswordHasher passwords = new ReversingPasswordHasher();
    private final AuthenticateUserInteractor interactor = new AuthenticateUserInteractor(
            users, passwords, (username, email) ->
                    new TokenIssuerPort.AccessToken("token-de-" + username + "-para-" + email, 3600));

    @Test
    void issues_a_token_for_the_username_and_the_registered_email() {
        register("rm368677", "segredo123");

        AuthenticateUserUseCase.Authentication authentication =
                interactor.execute(new AuthenticateUserUseCase.Command("rm368677", "segredo123"));

        assertEquals("token-de-rm368677-para-rm368677@fiap.com.br", authentication.accessToken());
        assertEquals(3600, authentication.expiresInSeconds());
    }

    @Test
    void refuses_a_wrong_password() {
        register("rm368677", "segredo123");

        assertThrows(InvalidCredentialsException.class, () -> interactor.execute(
                new AuthenticateUserUseCase.Command("rm368677", "senha-errada")));
    }

    @Test
    void refuses_an_unknown_username_with_the_same_exception_as_a_wrong_password() {
        assertThrows(InvalidCredentialsException.class, () -> interactor.execute(
                new AuthenticateUserUseCase.Command("rm000000", "segredo123")));
    }

    private void register(String username, String password) {
        users.save(new User(UUID.randomUUID(), username, username + "@fiap.com.br",
                passwords.hash(password), Instant.parse("2026-12-07T15:00:00Z")));
    }
}
