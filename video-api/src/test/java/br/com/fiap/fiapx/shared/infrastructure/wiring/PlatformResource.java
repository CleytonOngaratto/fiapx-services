package br.com.fiap.fiapx.shared.infrastructure.wiring;

import com.adobe.testing.s3mock.testcontainers.S3MockContainer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

public class PlatformResource implements QuarkusTestResourceLifecycleManager {

    private PostgreSQLContainer database;
    private RabbitMQContainer broker;
    private S3MockContainer storage;

    @Override
    public Map<String, String> start() {
        database = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine")
                .asCompatibleSubstituteFor("postgres"));
        database.withDatabaseName("fiapx").withUsername("fiapx").withPassword("fiapx");
        database.start();

        broker = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine")
                .asCompatibleSubstituteFor("rabbitmq"));
        broker.start();

        storage = new S3MockContainer("latest");
        storage.withInitialBuckets("fiapx-videos,fiapx-zips");
        storage.start();

        Map<String, String> config = new HashMap<>();
        config.put("quarkus.datasource.jdbc.url", database.getJdbcUrl());
        config.put("quarkus.datasource.username", database.getUsername());
        config.put("quarkus.datasource.password", database.getPassword());
        config.put("fiapx.rabbitmq.host", broker.getHost());
        config.put("fiapx.rabbitmq.port", String.valueOf(broker.getAmqpPort()));
        config.put("fiapx.rabbitmq.username", broker.getAdminUsername());
        config.put("fiapx.rabbitmq.password", broker.getAdminPassword());
        config.put("fiapx.rabbitmq.retry-delay", "PT1S");
        config.put("fiapx.outbox.poll-interval", "200ms");
        config.put("quarkus.s3.endpoint-override", storage.getHttpEndpoint());
        config.put("fiapx.s3.public-endpoint", storage.getHttpEndpoint());
        return config;
    }

    @Override
    public void stop() {
        if (storage != null) {
            storage.stop();
        }
        if (broker != null) {
            broker.stop();
        }
        if (database != null) {
            database.stop();
        }
    }
}
