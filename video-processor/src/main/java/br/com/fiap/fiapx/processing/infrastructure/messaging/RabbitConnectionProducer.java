package br.com.fiap.fiapx.processing.infrastructure.messaging;

import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class RabbitConnectionProducer {

    @ConfigProperty(name = "fiapx.rabbitmq.host")
    String host;

    @ConfigProperty(name = "fiapx.rabbitmq.port")
    int port;

    @ConfigProperty(name = "fiapx.rabbitmq.username")
    String username;

    @ConfigProperty(name = "fiapx.rabbitmq.password")
    String password;

    @Produces
    @ApplicationScoped
    public Connection connection() {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(host);
        factory.setPort(port);
        factory.setUsername(username);
        factory.setPassword(password);
        factory.setAutomaticRecoveryEnabled(true);
        factory.setTopologyRecoveryEnabled(true);
        try {
            return factory.newConnection("video-processor");
        } catch (IOException e) {
            throw new UncheckedIOException("nao foi possivel conectar ao RabbitMQ", e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("tempo esgotado ao conectar ao RabbitMQ", e);
        }
    }

    public void close(@Disposes Connection connection) {
        try {
            if (connection.isOpen()) {
                connection.close();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
