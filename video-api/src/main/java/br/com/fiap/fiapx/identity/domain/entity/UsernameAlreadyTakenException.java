package br.com.fiap.fiapx.identity.domain.entity;

public class UsernameAlreadyTakenException extends RuntimeException {

    public UsernameAlreadyTakenException(String username) {
        super("usuario %s ja existe".formatted(username));
    }
}
