package br.com.fiap.fiapx.identity.adapter.presenter;

import br.com.fiap.fiapx.identity.domain.entity.User;

public record UserResponse(String id, String username, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.id().toString(), user.username(), user.email());
    }
}
