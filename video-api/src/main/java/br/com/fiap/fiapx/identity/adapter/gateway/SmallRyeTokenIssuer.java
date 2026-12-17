package br.com.fiap.fiapx.identity.adapter.gateway;

import br.com.fiap.fiapx.identity.usecase.port.out.TokenIssuerPort;
import io.smallrye.jwt.build.Jwt;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class SmallRyeTokenIssuer implements TokenIssuerPort {

    private final long lifespanSeconds;

    // A mesma propriedade que o SmallRye le para calcular o exp do token: lida aqui para que o
    // expiresInSeconds da resposta nao possa divergir do exp assinado.
    public SmallRyeTokenIssuer(
            @ConfigProperty(name = "smallrye.jwt.new-token.lifespan") long lifespanSeconds) {
        this.lifespanSeconds = lifespanSeconds;
    }

    @Override
    public AccessToken issueFor(String username, String email) {
        return new AccessToken(Jwt.subject(username).claim("email", email).sign(), lifespanSeconds);
    }
}
