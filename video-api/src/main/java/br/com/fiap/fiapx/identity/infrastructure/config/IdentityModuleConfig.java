package br.com.fiap.fiapx.identity.infrastructure.config;

import br.com.fiap.fiapx.identity.usecase.interactor.AuthenticateUserInteractor;
import br.com.fiap.fiapx.identity.usecase.interactor.RegisterUserInteractor;
import br.com.fiap.fiapx.identity.usecase.port.in.AuthenticateUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.in.RegisterUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.out.PasswordHasherPort;
import br.com.fiap.fiapx.identity.usecase.port.out.TokenIssuerPort;
import br.com.fiap.fiapx.identity.usecase.port.out.UserRepositoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;

@ApplicationScoped
public class IdentityModuleConfig {

    @Produces
    @ApplicationScoped
    public RegisterUserUseCase registerUser(UserRepositoryPort users, PasswordHasherPort passwords,
                                            Clock clock) {
        return new RegisterUserInteractor(users, passwords, clock);
    }

    @Produces
    @ApplicationScoped
    public AuthenticateUserUseCase authenticateUser(UserRepositoryPort users,
                                                    PasswordHasherPort passwords,
                                                    TokenIssuerPort tokens) {
        return new AuthenticateUserInteractor(users, passwords, tokens);
    }
}
