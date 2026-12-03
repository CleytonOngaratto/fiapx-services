package br.com.fiap.fiapx.video.usecase.port.in;

import java.util.UUID;

public interface MarkVideoQueuedUseCase {

    void markQueued(UUID videoId);
}
