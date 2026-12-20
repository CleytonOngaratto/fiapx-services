package br.com.fiap.fiapx.processing.infrastructure.messaging;

import br.com.fiap.fiapx.processing.adapter.dto.VideoFailedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessingStartedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.jboss.logging.Logger;

public class VideoMessageHandler {

    private static final Logger LOG = Logger.getLogger(VideoMessageHandler.class);
    private static final AMQP.BasicProperties JSON_PERSISTENT = new AMQP.BasicProperties.Builder()
            .contentType("application/json")
            .deliveryMode(2)
            .build();

    private final ProcessVideoUseCase useCase;
    private final ObjectMapper objectMapper;
    private final int maxAttempts;
    private final Duration confirmTimeout;

    public VideoMessageHandler(ProcessVideoUseCase useCase, ObjectMapper objectMapper,
                               int maxAttempts, Duration confirmTimeout) {
        this.useCase = useCase;
        this.objectMapper = objectMapper;
        this.maxAttempts = maxAttempts;
        this.confirmTimeout = confirmTimeout;
    }

    public void handle(Channel channel, Delivery delivery) throws IOException {
        long deliveryTag = delivery.getEnvelope().getDeliveryTag();
        long rejections = DeliveryAttempts.rejectedCount(
                delivery.getProperties().getHeaders(), MessagingTopology.SUBMITTED_QUEUE);

        if (DeliveryAttempts.exhausted(rejections, maxAttempts)) {
            deadLetter(channel, delivery, rejections, "tentativas esgotadas");
            ackAfterConfirms(channel, deliveryTag);
            return;
        }

        try {
            VideoSubmittedMessage message = objectMapper.readValue(
                    delivery.getBody(), VideoSubmittedMessage.class);
            publishProcessingStarted(channel, message);
            ProcessVideoUseCase.Result result = useCase.process(new ProcessVideoUseCase.Command(
                    message.videoId(), message.ownerId(), message.sourceKey()));
            publishProcessed(channel, message, result);
            ackAfterConfirms(channel, deliveryTag);
        } catch (ProcessingException e) {
            if (e.retryable()) {
                LOG.warnf("falha recuperavel (%s): %s", e.errorCode(), e.getMessage());
                channel.basicReject(deliveryTag, false);
                return;
            }
            // Erro permanente nao entra no anel: repetir um arquivo que nao e video so
            // atrasa a notificacao do RF5 em 3 x o TTL do retry.
            publishFailed(channel, delivery, e.errorCode().name(), e.getMessage(), rejections + 1);
            republishToDeadLetter(channel, delivery);
            ackAfterConfirms(channel, deliveryTag);
        } catch (IOException | RuntimeException e) {
            LOG.warnf("falha inesperada, devolvendo ao anel: %s", e.getMessage());
            channel.basicReject(deliveryTag, false);
        }
    }

    // Ack antes do confirm do broker perde o resultado sem sinal nenhum: a entrega sai da fila
    // e a publicacao que ninguem confirmou pode nunca ter existido. O video ficaria preso em
    // QUEUED para sempre, sem DLQ e sem o RF5.
    private void ackAfterConfirms(Channel channel, long deliveryTag) throws IOException {
        try {
            channel.waitForConfirmsOrDie(confirmTimeout.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("espera do confirm interrompida", e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("broker nao confirmou dentro de " + confirmTimeout, e);
        }
        channel.basicAck(deliveryTag, false);
    }

    private void deadLetter(Channel channel, Delivery delivery, long rejections, String reason)
            throws IOException {
        publishFailed(channel, delivery, ProcessingErrorCode.RETRIES_EXHAUSTED.name(),
                reason, rejections);
        republishToDeadLetter(channel, delivery);
    }

    private void republishToDeadLetter(Channel channel, Delivery delivery) throws IOException {
        channel.basicPublish(MessagingTopology.DEAD_LETTER_EXCHANGE,
                MessagingTopology.SUBMITTED_KEY,
                delivery.getProperties(),
                delivery.getBody());
    }

    // Publicado ANTES de process() de proposito: o valor do evento e dizer que a extracao
    // comecou, e o ack so vem depois dela. Nao ha espera de confirm aqui porque o
    // ackAfterConfirms do fim do fluxo cobre os dois publishes do mesmo canal; perder este
    // evento numa falha recuperavel e inofensivo, ja que QUEUED -> COMPLETED segue valido.
    private void publishProcessingStarted(Channel channel, VideoSubmittedMessage message)
            throws IOException {
        publish(channel, MessagingTopology.PROCESSING_KEY, new VideoProcessingStartedMessage(
                UUID.randomUUID().toString(),
                message.videoId(),
                message.ownerId(),
                Instant.now().toString()));
    }

    private void publishProcessed(Channel channel, VideoSubmittedMessage message,
                                  ProcessVideoUseCase.Result result) throws IOException {
        VideoProcessedMessage event = new VideoProcessedMessage(
                UUID.randomUUID().toString(),
                message.videoId(),
                message.ownerId(),
                result.zipKey(),
                result.frameCount(),
                result.zipSizeBytes(),
                text(result.zipExpiresAt()),
                Instant.now().toString());
        publish(channel, MessagingTopology.PROCESSED_KEY, event);
    }

    private void publishFailed(Channel channel, Delivery delivery, String errorCode,
                               String errorMessage, long attempts) throws IOException {
        VideoSubmittedMessage message = readQuietly(delivery);
        VideoFailedMessage event = new VideoFailedMessage(
                UUID.randomUUID().toString(),
                message == null ? null : message.videoId(),
                message == null ? null : message.ownerId(),
                message == null ? null : message.recipientEmail(),
                errorCode,
                errorMessage,
                attempts,
                Instant.now().toString());
        publish(channel, MessagingTopology.FAILED_KEY, event);
    }

    private void publish(Channel channel, String routingKey, Object event) throws IOException {
        channel.basicPublish(MessagingTopology.WORK_EXCHANGE, routingKey, JSON_PERSISTENT,
                objectMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8));
    }

    private String text(Instant value) {
        return value == null ? null : value.toString();
    }

    private VideoSubmittedMessage readQuietly(Delivery delivery) {
        try {
            return objectMapper.readValue(delivery.getBody(), VideoSubmittedMessage.class);
        } catch (IOException e) {
            return null;
        }
    }
}
