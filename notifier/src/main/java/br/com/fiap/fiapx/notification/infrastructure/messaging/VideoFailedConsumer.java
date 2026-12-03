package br.com.fiap.fiapx.notification.infrastructure.messaging;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.Delivery;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class VideoFailedConsumer {

    private static final Logger LOG = Logger.getLogger(VideoFailedConsumer.class);

    @Inject
    Connection connection;

    @Inject
    VideoFailedHandler handler;

    @ConfigProperty(name = "fiapx.rabbitmq.prefetch")
    int prefetch;

    @ConfigProperty(name = "fiapx.rabbitmq.consumer-enabled")
    boolean enabled;

    private Channel channel;

    void onStart(@Observes StartupEvent event) {
        if (!enabled) {
            LOG.info("consumidor de falhas desligado por configuracao");
            return;
        }
        try {
            channel = connection.createChannel();
            MessagingTopology.declare(channel);
            channel.basicQos(prefetch);
            channel.basicConsume(MessagingTopology.NOTIFICATIONS_QUEUE, false,
                    (tag, delivery) -> consume(delivery),
                    tag -> LOG.warnf("consumidor %s cancelado pelo broker", tag));
            LOG.infof("consumindo %s com prefetch %d",
                    MessagingTopology.NOTIFICATIONS_QUEUE, prefetch);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao iniciar o consumidor de falhas", e);
        }
    }

    private void consume(Delivery delivery) throws IOException {
        long deliveryTag = delivery.getEnvelope().getDeliveryTag();
        try {
            handler.handle(delivery.getBody());
            channel.basicAck(deliveryTag, false);
        } catch (MalformedFailureException e) {
            LOG.errorf("evento de falha descartado: %s", e.getMessage());
            channel.basicAck(deliveryTag, false);
        } catch (RuntimeException e) {
            LOG.warnf("falha ao enviar o e-mail, devolvendo a fila: %s", e.getMessage());
            channel.basicNack(deliveryTag, false, true);
        }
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
            LOG.debugf("falha ao fechar canal: %s", e.getMessage());
        }
    }
}
