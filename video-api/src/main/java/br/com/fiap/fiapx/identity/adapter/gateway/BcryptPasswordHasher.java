package br.com.fiap.fiapx.identity.adapter.gateway;

import br.com.fiap.fiapx.identity.usecase.port.out.PasswordHasherPort;
import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class BcryptPasswordHasher implements PasswordHasherPort {

    @Override
    public String hash(String plaintext) {
        return BcryptUtil.bcryptHash(plaintext);
    }

    @Override
    public boolean matches(String plaintext, String hash) {
        return BcryptUtil.matches(plaintext, hash);
    }
}
