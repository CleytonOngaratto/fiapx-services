package br.com.fiap.fiapx.processing.infrastructure.health;

import com.rabbitmq.client.Connection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

@Readiness
@ApplicationScoped
public class BrokerReadinessCheck implements HealthCheck {

    @Inject
    Connection connection;

    @Override
    public HealthCheckResponse call() {
        boolean open = connection.isOpen();
        return HealthCheckResponse.builder()
                .name("rabbitmq-connection")
                .status(open)
                .withData("address", String.valueOf(connection.getAddress()))
                .build();
    }
}
