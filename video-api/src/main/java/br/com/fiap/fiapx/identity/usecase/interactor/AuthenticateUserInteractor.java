package br.com.fiap.fiapx.identity.usecase.interactor;

import br.com.fiap.fiapx.identity.domain.entity.InvalidCredentialsException;
import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.usecase.port.in.AuthenticateUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.out.PasswordHasherPort;
import br.com.fiap.fiapx.identity.usecase.port.out.TokenIssuerPort;
import br.com.fiap.fiapx.identity.usecase.port.out.UserRepositoryPort;

public class AuthenticateUserInteractor implements AuthenticateUserUseCase {

    private final UserRepositoryPort users;
    private final PasswordHasherPort passwords;
    private final TokenIssuerPort tokens;

    public AuthenticateUserInteractor(UserRepositoryPort users, PasswordHasherPort passwords,
                                      TokenIssuerPort tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    @Override
    public Authentication execute(Command command) {
        User user = users.findByUsername(command.username())
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwords.matches(command.password(), user.passwordHash())) {
            throw new InvalidCredentialsException();
        }

        TokenIssuerPort.AccessToken token = tokens.issueFor(user.username(), user.email());
        return new Authentication(token.value(), token.expiresInSeconds());
    }
}
