package br.com.fiap.fiapx.processing.infrastructure.messaging;

import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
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
public class VideoSubmittedConsumer {

    private static final Logger LOG = Logger.getLogger(VideoSubmittedConsumer.class);

    @Inject
    Connection connection;

    @Inject
    ProcessVideoUseCase useCase;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "fiapx.rabbitmq.retry-delay")
    Duration retryDelay;

    @ConfigProperty(name = "fiapx.rabbitmq.max-attempts")
    int maxAttempts;

    @ConfigProperty(name = "fiapx.rabbitmq.confirm-timeout")
    Duration confirmTimeout;

    @ConfigProperty(name = "fiapx.rabbitmq.prefetch")
    int prefetch;

    @ConfigProperty(name = "fiapx.rabbitmq.consumer-enabled")
    boolean enabled;

    private Channel channel;

    void onStart(@Observes StartupEvent event) {
        if (!enabled) {
            LOG.info("consumidor desligado por configuracao");
            return;
        }
        VideoMessageHandler handler =
                new VideoMessageHandler(useCase, objectMapper, maxAttempts, confirmTimeout);
        try {
            channel = connection.createChannel();
            channel.confirmSelect();
            MessagingTopology.declare(channel, retryDelay);
            channel.basicQos(prefetch);
            channel.basicConsume(MessagingTopology.SUBMITTED_QUEUE, false,
                    (tag, delivery) -> handler.handle(channel, delivery),
                    tag -> LOG.warnf("consumidor %s cancelado pelo broker", tag));
            LOG.infof("consumindo %s com prefetch %d", MessagingTopology.SUBMITTED_QUEUE, prefetch);
        } catch (IOException e) {
            throw new UncheckedIOException("falha ao iniciar o consumidor", e);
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
