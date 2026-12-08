package br.com.fiap.fiapx.identity.usecase.port.in;

public interface AuthenticateUserUseCase {

    Authentication execute(Command command);

    record Command(String username, String password) {}

    record Authentication(String accessToken, long expiresInSeconds) {}
}
