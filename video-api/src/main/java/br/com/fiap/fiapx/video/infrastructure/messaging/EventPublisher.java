package br.com.fiap.fiapx.video.infrastructure.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import io.quarkus.runtime.ShutdownEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class EventPublisher {

    private static final Logger LOG = Logger.getLogger(EventPublisher.class);
    private static final AMQP.BasicProperties JSON_PERSISTENT = new AMQP.BasicProperties.Builder()
            .contentType("application/json")
            .deliveryMode(2)
            .build();

    @Inject
    Connection connection;

    @ConfigProperty(name = "fiapx.rabbitmq.retry-delay")
    Duration retryDelay;

    @ConfigProperty(name = "fiapx.rabbitmq.confirm-timeout")
    Duration confirmTimeout;

    private Channel channel;

    public synchronized void publish(String routingKey, String payload) {
        try {
            channel().basicPublish(MessagingTopology.WORK_EXCHANGE, routingKey, JSON_PERSISTENT,
                    payload.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao publicar " + routingKey, e);
        }
    }

    // Sem o confirm do broker, "publiquei" quer dizer apenas "escrevi no socket": marcar a
    // linha do outbox como enviada ali seria perder a mensagem sem nenhum sinal.
    public synchronized void awaitConfirms() {
        try {
            channel().waitForConfirmsOrDie(confirmTimeout.toMillis());
        } catch (IOException e) {
            throw new UncheckedIOException("broker rejeitou a publicacao", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("espera do confirm interrompida", e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("broker nao confirmou dentro de " + confirmTimeout, e);
        }
    }

    private Channel channel() throws IOException {
        if (channel == null || !channel.isOpen()) {
            channel = connection.createChannel();
            MessagingTopology.declare(channel, retryDelay);
            channel.confirmSelect();
        }
        return channel;
    }

    void onStop(@Observes ShutdownEvent event) {
        if (channel == null) {
            return;
        }
        try {
            if (channel.isOpen()) {
                channel.close();
            }
        } catch (IOException | TimeoutException e) {
            LOG.debugf("falha ao fechar canal do publisher: %s", e.getMessage());
        }
    }
}
