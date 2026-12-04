package br.com.fiap.fiapx.video.infrastructure.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import java.net.URI;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@ApplicationScoped
public class S3PresignerProducer {

    // Endpoint do PRESIGNER, separado do `quarkus.s3.endpoint-override` de propósito: a URL
    // assinada é consumida pelo NAVEGADOR, que não resolve o host interno do cluster.
    @ConfigProperty(name = "fiapx.s3.public-endpoint")
    String publicEndpoint;

    @ConfigProperty(name = "fiapx.s3.region")
    String region;

    // Chave explícita em vez de deduzir do vazio: propriedade de perfil com valor vazio é
    // tratada como AUSENTE pelo SmallRye e cai de volta no valor do perfil padrão — medido em
    // 2026-12-03, quando `%s3real.fiapx.s3.access-key=` deixou a URL assinada com a chave
    // `test` do ambiente local.
    @ConfigProperty(name = "fiapx.s3.credentials")
    String credentialsMode;

    @ConfigProperty(name = "fiapx.s3.path-style")
    boolean pathStyle;

    @ConfigProperty(name = "fiapx.s3.access-key")
    Optional<String> accessKey;

    @ConfigProperty(name = "fiapx.s3.secret-key")
    Optional<String> secretKey;

    @ConfigProperty(name = "fiapx.s3.session-token")
    Optional<String> sessionToken;

    @Produces
    @ApplicationScoped
    public S3Presigner presigner() {
        return S3Presigner.builder()
                .region(Region.of(region))
                .endpointOverride(URI.create(publicEndpoint))
                .credentialsProvider(credentials())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyle)
                        .build())
                .build();
    }

    // A credencial do Learner Lab é TEMPORÁRIA e vem com `aws_session_token`:
    // AwsBasicCredentials ignora o token e a assinatura sai inválida. No modo `default` o
    // provedor padrão lê ~/.aws/credentials, variáveis de ambiente e metadata — e é ele que
    // sabe carregar o token de sessão.
    private AwsCredentialsProvider credentials() {
        if ("default".equals(credentialsMode)) {
            return DefaultCredentialsProvider.create();
        }
        String key = accessKey.orElseThrow(
                () -> new IllegalStateException("fiapx.s3.access-key ausente"));
        String secret = secretKey.orElseThrow(
                () -> new IllegalStateException("fiapx.s3.secret-key ausente"));
        AwsCredentials credentials = sessionToken.filter(token -> !token.isBlank())
                .map(token -> (AwsCredentials) AwsSessionCredentials.create(key, secret, token))
                .orElseGet(() -> AwsBasicCredentials.create(key, secret));
        return StaticCredentialsProvider.create(credentials);
    }

    void close(@Disposes S3Presigner presigner) {
        presigner.close();
    }
}
