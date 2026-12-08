package br.com.fiap.fiapx.identity.infrastructure.mapper;

import br.com.fiap.fiapx.identity.domain.entity.User;
import br.com.fiap.fiapx.identity.infrastructure.persistence.AppUserJpaEntity;

public final class AppUserEntityMapper {

    private AppUserEntityMapper() {}

    public static User toDomain(AppUserJpaEntity entity) {
        return new User(
                entity.getId(),
                entity.getUsername(),
                entity.getEmail(),
                entity.getPasswordHash(),
                entity.getCreatedAt());
    }

    public static AppUserJpaEntity toEntity(User user) {
        return AppUserJpaEntity.builder()
                .id(user.id())
                .username(user.username())
                .email(user.email())
                .passwordHash(user.passwordHash())
                .createdAt(user.createdAt())
                .build();
    }
}
