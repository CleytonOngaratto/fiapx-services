package br.com.fiap.fiapx.processing.infrastructure.wiring;

import com.adobe.testing.s3mock.testcontainers.S3MockContainer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

public class BrokerAndStorageResource implements QuarkusTestResourceLifecycleManager {

    private RabbitMQContainer broker;
    private S3MockContainer storage;

    @Override
    public Map<String, String> start() {
        broker = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine")
                .asCompatibleSubstituteFor("rabbitmq"));
        broker.start();

        storage = new S3MockContainer("latest");
        storage.withInitialBuckets("fiapx-videos,fiapx-zips");
        storage.start();

        Map<String, String> config = new HashMap<>();
        config.put("fiapx.rabbitmq.host", broker.getHost());
        config.put("fiapx.rabbitmq.port", String.valueOf(broker.getAmqpPort()));
        config.put("fiapx.rabbitmq.username", broker.getAdminUsername());
        config.put("fiapx.rabbitmq.password", broker.getAdminPassword());
        config.put("fiapx.rabbitmq.retry-delay", "PT1S");
        config.put("quarkus.s3.endpoint-override", storage.getHttpEndpoint());
        config.put("fiapx.test.broker.management-url", broker.getHttpUrl());
        return config;
    }

    @Override
    public void stop() {
        if (broker != null) {
            broker.stop();
        }
        if (storage != null) {
            storage.stop();
        }
    }
}
