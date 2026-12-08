package br.com.fiap.fiapx.shared.infrastructure.wiring;

import io.smallrye.jwt.build.Jwt;
import java.time.Instant;

public final class TestTokens {

    // Uma hora, nao um minuto: o SmallRye tolera mp.jwt.verify.clock.skew, 60 s por default, e
    // um exp recem-vencido seria ACEITO. Apertar este valor faz o teste de 401 virar verde
    // mentindo.
    private static final long WELL_PAST_ANY_SKEW_SECONDS = 3600;

    private TestTokens() {}

    // Token assinado de verdade com o par descartavel de src/test/resources/, em vez de
    // @TestSecurity: a anotacao curto-circuita a verificacao, entao um mp.jwt.verify.issuer
    // errado passaria no teste e so apareceria no cluster, como 401 em tudo.
    public static String bearerFor(String username) {
        return Jwt.subject(username).sign();
    }

    // Assinado com a chave certa e issuer errado: separa "a assinatura confere" de "o emissor
    // confere". Sem mp.jwt.verify.issuer casando com smallrye.jwt.new-token.issuer, um token de
    // qualquer emissor com esta chave passaria.
    public static String bearerFromAnotherIssuer(String username) {
        return Jwt.subject(username).issuer("https://intruso.local/auth").sign();
    }

    public static String expiredBearerFor(String username) {
        return Jwt.subject(username)
                .expiresAt(Instant.now().minusSeconds(WELL_PAST_ANY_SKEW_SECONDS))
                .sign();
    }
}
