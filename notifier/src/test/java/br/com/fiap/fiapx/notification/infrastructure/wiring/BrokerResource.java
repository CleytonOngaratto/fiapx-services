package br.com.fiap.fiapx.notification.infrastructure.wiring;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

public class BrokerResource implements QuarkusTestResourceLifecycleManager {

    private RabbitMQContainer broker;

    @Override
    public Map<String, String> start() {
        broker = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine")
                .asCompatibleSubstituteFor("rabbitmq"));
        broker.start();

        Map<String, String> config = new HashMap<>();
        config.put("fiapx.rabbitmq.host", broker.getHost());
        config.put("fiapx.rabbitmq.port", String.valueOf(broker.getAmqpPort()));
        config.put("fiapx.rabbitmq.username", broker.getAdminUsername());
        config.put("fiapx.rabbitmq.password", broker.getAdminPassword());
        return config;
    }

    @Override
    public void stop() {
        if (broker != null) {
            broker.stop();
        }
    }
}
