package br.com.fiap.fiapx.identity.usecase.port.out;

public interface PasswordHasherPort {

    String hash(String plaintext);

    boolean matches(String plaintext, String hash);
}
