package br.com.fiap.fiapx.video.usecase.port.in;

import java.time.Instant;
import java.util.UUID;

public interface ApplyProcessingResultUseCase {

    void applyStarted(Started started);

    void applyProcessed(Processed processed);

    void applyFailed(String messageId, UUID videoId, String errorCode,
                     String errorMessage, int attempts);

    record Started(String messageId, UUID videoId) {
    }

    record Processed(String messageId, UUID videoId, String zipKey, int frameCount,
                     long zipSizeBytes, Instant zipExpiresAt) {
    }
}
