package br.com.fiap.fiapx.identity.usecase.port.out;

public interface TokenIssuerPort {

    AccessToken issueFor(String username);

    record AccessToken(String value, long expiresInSeconds) {}
}
