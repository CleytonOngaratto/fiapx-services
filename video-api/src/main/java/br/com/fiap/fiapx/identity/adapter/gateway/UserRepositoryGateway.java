package br.com.fiap.fiapx.identity.adapter.gateway;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.infrastructure.mapper.AppUserEntityMapper;
import br.com.fiap.fiapx.identity.infrastructure.persistence.AppUserJpaEntity;
import br.com.fiap.fiapx.identity.usecase.port.out.UserRepositoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.util.Optional;

@ApplicationScoped
public class UserRepositoryGateway implements UserRepositoryPort {

    private final EntityManager entityManager;

    public UserRepositoryGateway(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public User save(User user) {
        AppUserJpaEntity entity = AppUserEntityMapper.toEntity(user);
        entityManager.persist(entity);
        entityManager.flush();
        return AppUserEntityMapper.toDomain(entity);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return entityManager.createQuery(
                        "select u from AppUserJpaEntity u where u.username = :username",
                        AppUserJpaEntity.class)
                .setParameter("username", username)
                .getResultStream()
                .findFirst()
                .map(AppUserEntityMapper::toDomain);
    }
}
