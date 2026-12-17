package br.com.fiap.fiapx.video.infrastructure.messaging;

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
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class VideoResultConsumer {

    private static final Logger LOG = Logger.getLogger(VideoResultConsumer.class);

    @Inject
    Connection connection;

    // Injetado em vez de chamado direto: a transacao do handler vem de um interceptador, e
    // auto-invocacao dentro do callback do consumidor passaria por fora dele.
    @Inject
    VideoResultHandler handler;

    @ConfigProperty(name = "fiapx.rabbitmq.retry-delay")
    Duration retryDelay;

    @ConfigProperty(name = "fiapx.rabbitmq.confirm-timeout")
    Duration confirmTimeout;

    @ConfigProperty(name = "fiapx.rabbitmq.max-attempts")
    int maxAttempts;

    @ConfigProperty(name = "fiapx.rabbitmq.prefetch")
    int prefetch;

    @ConfigProperty(name = "fiapx.rabbitmq.consumer-enabled")
    boolean enabled;

    private Channel channel;
    private VideoResultDispatcher dispatcher;

    void onStart(@Observes StartupEvent event) {
        if (!enabled) {
            LOG.info("consumidor de resultados desligado por configuracao");
            return;
        }
        try {
            channel = connection.createChannel();
            MessagingTopology.declare(channel, retryDelay);
            // O confirmSelect do EventPublisher e de OUTRO canal e nao cobre este: sem ele a
            // republicacao no anel pode nunca ter acontecido com o ack ja entregue.
            channel.confirmSelect();
            channel.basicQos(prefetch);
            dispatcher = new VideoResultDispatcher(maxAttempts, confirmTimeout);
            channel.basicConsume(MessagingTopology.RESULTS_QUEUE, false,
                    (tag, delivery) -> consume(delivery),
                    tag -> LOG.warnf("consumidor %s cancelado pelo broker", tag));
            LOG.infof("consumindo %s com prefetch %d", MessagingTopology.RESULTS_QUEUE, prefetch);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao iniciar o consumidor de resultados", e);
        }
    }

    private void consume(Delivery delivery) throws IOException {
        long deliveryTag = delivery.getEnvelope().getDeliveryTag();
        try {
            handler.handle(VideoResultDispatcher.routingKey(delivery), delivery.getBody());
            channel.basicAck(deliveryTag, false);
        } catch (MalformedResultException e) {
            LOG.errorf("resultado malformado, indo para a dlq: %s", e.getMessage());
            dispatcher.deadLetter(channel, delivery);
        } catch (RuntimeException e) {
            LOG.warnf("falha ao aplicar resultado, devolvendo ao anel: %s", e.getMessage());
            dispatcher.retryOrDeadLetter(channel, delivery);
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
