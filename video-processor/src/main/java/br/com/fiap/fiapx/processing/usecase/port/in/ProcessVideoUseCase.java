package br.com.fiap.fiapx.processing.usecase.port.in;

import java.time.Instant;

public interface ProcessVideoUseCase {

    Result process(Command command);

    record Command(String videoId, String ownerId, String sourceKey) {
    }

    record Result(String zipKey, int frameCount, long zipSizeBytes, Instant zipExpiresAt,
                  boolean alreadyProcessed) {
    }
}
