package br.com.fiap.fiapx.video.usecase.port.in;

import java.util.UUID;

public interface ApplyProcessingResultUseCase {

    void applyProcessed(String messageId, UUID videoId, String zipKey,
                        int frameCount, long zipSizeBytes);

    void applyFailed(String messageId, UUID videoId, String errorCode,
                     String errorMessage, int attempts);
}
