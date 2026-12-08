package br.com.fiap.fiapx.identity.usecase.interactor;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.domain.entity.UsernameAlreadyTakenException;
import br.com.fiap.fiapx.identity.usecase.port.in.RegisterUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.out.PasswordHasherPort;
import br.com.fiap.fiapx.identity.usecase.port.out.UserRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

public class RegisterUserInteractor implements RegisterUserUseCase {

    private final UserRepositoryPort users;
    private final PasswordHasherPort passwords;
    private final Clock clock;

    public RegisterUserInteractor(UserRepositoryPort users, PasswordHasherPort passwords, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.clock = clock;
    }

    @Override
    public User execute(Command command) {
        if (users.findByUsername(command.username()).isPresent()) {
            throw new UsernameAlreadyTakenException(command.username());
        }

        return users.save(new User(UUID.randomUUID(), command.username(), command.email(),
                passwords.hash(command.password()), Instant.now(clock)));
    }
}
