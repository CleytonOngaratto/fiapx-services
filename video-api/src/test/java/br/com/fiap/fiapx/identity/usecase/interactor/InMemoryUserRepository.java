package br.com.fiap.fiapx.identity.usecase.interactor;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.usecase.port.out.UserRepositoryPort;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

class InMemoryUserRepository implements UserRepositoryPort {

    private final Map<String, User> rows = new LinkedHashMap<>();

    @Override
    public User save(User user) {
        rows.put(user.username(), user);
        return user;
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return Optional.ofNullable(rows.get(username));
    }
}
