package br.com.fiap.fiapx.notification.infrastructure.messaging;

import br.com.fiap.fiapx.notification.adapter.dto.VideoFailedMessage;
import br.com.fiap.fiapx.notification.domain.entity.FailureNotice;
import br.com.fiap.fiapx.notification.usecase.port.in.NotifyFailureUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;

@ApplicationScoped
public class VideoFailedHandler {

    @Inject
    NotifyFailureUseCase notifyFailure;

    @Inject
    ObjectMapper objectMapper;

    public void handle(byte[] body) {
        VideoFailedMessage message = read(body);
        try {
            notifyFailure.notifyFailure(new FailureNotice(
                    message.videoId(),
                    message.ownerId(),
                    message.recipientEmail(),
                    message.errorCode(),
                    message.errorMessage(),
                    (int) message.attempts(),
                    failedAt(message.failedAt())));
        } catch (IllegalArgumentException e) {
            throw new MalformedFailureException("evento de falha incompleto: " + e.getMessage(), e);
        }
    }

    private VideoFailedMessage read(byte[] body) {
        try {
            return objectMapper.readValue(body, VideoFailedMessage.class);
        } catch (IOException e) {
            throw new MalformedFailureException("corpo ilegivel para VideoFailedMessage", e);
        }
    }

    // Horario ilegivel nao justifica perder a notificacao: o e-mail do RF5 vale mais que o
    // carimbo de tempo, que o proprio corpo marca como nao informado.
    private Instant failedAt(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
