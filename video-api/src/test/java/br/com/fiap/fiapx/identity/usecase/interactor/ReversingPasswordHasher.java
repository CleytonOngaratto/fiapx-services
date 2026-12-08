package br.com.fiap.fiapx.identity.usecase.interactor;

import br.com.fiap.fiapx.identity.usecase.port.out.PasswordHasherPort;

class ReversingPasswordHasher implements PasswordHasherPort {

    @Override
    public String hash(String plaintext) {
        return new StringBuilder(plaintext).reverse().toString();
    }

    @Override
    public boolean matches(String plaintext, String hash) {
        return hash(plaintext).equals(hash);
    }
}
