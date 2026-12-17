package br.com.fiap.fiapx.notification.domain.entity;

import java.time.Instant;

public record FailureNotice(String videoId,
                            String ownerId,
                            String recipientEmail,
                            String errorCode,
                            String errorMessage,
                            int attempts,
                            Instant failedAt) {

    public FailureNotice {
        if (videoId == null || videoId.isBlank()) {
            throw new IllegalArgumentException("videoId obrigatorio");
        }
        if (ownerId == null || ownerId.isBlank()) {
            throw new IllegalArgumentException("ownerId obrigatorio");
        }
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts nao pode ser negativo");
        }
    }

    public boolean exhausted(int maxAttempts) {
        return attempts >= maxAttempts;
    }
}
