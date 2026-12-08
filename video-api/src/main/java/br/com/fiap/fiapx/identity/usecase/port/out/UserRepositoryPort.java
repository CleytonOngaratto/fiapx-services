package br.com.fiap.fiapx.identity.usecase.port.out;

import br.com.fiap.fiapx.identity.domain.entity.User;
import java.util.Optional;

public interface UserRepositoryPort {

    User save(User user);

    Optional<User> findByUsername(String username);
}
