package br.com.fiap.fiapx.identity.adapter.presenter;

import br.com.fiap.fiapx.identity.usecase.port.in.AuthenticateUserUseCase;

public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {

    public static TokenResponse from(AuthenticateUserUseCase.Authentication authentication) {
        return new TokenResponse(
                authentication.accessToken(), "Bearer", authentication.expiresInSeconds());
    }
}
