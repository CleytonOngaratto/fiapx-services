package br.com.fiap.fiapx.video.infrastructure.messaging;

import br.com.fiap.fiapx.video.adapter.dto.VideoFailedMessage;
import br.com.fiap.fiapx.video.adapter.dto.VideoProcessedMessage;
import br.com.fiap.fiapx.video.adapter.dto.VideoProcessingStartedMessage;
import br.com.fiap.fiapx.video.usecase.port.in.ApplyProcessingResultUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

@ApplicationScoped
public class VideoResultHandler {

    @Inject
    ApplyProcessingResultUseCase applyResult;

    @Inject
    ObjectMapper objectMapper;

    @Transactional
    public void handle(String routingKey, byte[] body) {
        switch (routingKey) {
            case MessagingTopology.PROCESSING_KEY ->
                    applyStarted(read(body, VideoProcessingStartedMessage.class));
            case MessagingTopology.PROCESSED_KEY -> applyProcessed(read(body, VideoProcessedMessage.class));
            case MessagingTopology.FAILED_KEY -> applyFailed(read(body, VideoFailedMessage.class));
            default -> throw new MalformedResultException("routing key inesperada: " + routingKey);
        }
    }

    private void applyStarted(VideoProcessingStartedMessage message) {
        applyResult.applyStarted(new ApplyProcessingResultUseCase.Started(
                required(message.messageId(), "messageId"),
                videoId(message.videoId())));
    }

    private void applyProcessed(VideoProcessedMessage message) {
        applyResult.applyProcessed(new ApplyProcessingResultUseCase.Processed(
                required(message.messageId(), "messageId"),
                videoId(message.videoId()),
                required(message.zipKey(), "zipKey"),
                message.frameCount(),
                message.zipSizeBytes(),
                zipExpiresAt(message.zipExpiresAt())));
    }

    // Expiracao ilegivel nao justifica perder o resultado: o zip existe, e a data e um
    // enfeite do RF4. O S3Mock nem sequer anota expiracao, entao null aqui e o normal local.
    private Instant zipExpiresAt(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private void applyFailed(VideoFailedMessage message) {
        applyResult.applyFailed(
                required(message.messageId(), "messageId"),
                videoId(message.videoId()),
                message.errorCode(),
                message.errorMessage(),
                (int) message.attempts());
    }

    private <T> T read(byte[] body, Class<T> type) {
        try {
            return objectMapper.readValue(body, type);
        } catch (IOException e) {
            throw new MalformedResultException("corpo ilegivel para " + type.getSimpleName(), e);
        }
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new MalformedResultException(field + " ausente no evento de resultado");
        }
        return value;
    }

    private UUID videoId(String value) {
        try {
            return UUID.fromString(required(value, "videoId"));
        } catch (IllegalArgumentException e) {
            throw new MalformedResultException("videoId nao e um UUID: " + value, e);
        }
    }
}
