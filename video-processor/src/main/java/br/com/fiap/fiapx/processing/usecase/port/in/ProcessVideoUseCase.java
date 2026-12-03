package br.com.fiap.fiapx.processing.usecase.port.in;

public interface ProcessVideoUseCase {

    Result process(Command command);

    record Command(String videoId, String ownerId, String sourceKey) {
    }

    record Result(String zipKey, int frameCount, long zipSizeBytes, boolean alreadyProcessed) {
    }
}
