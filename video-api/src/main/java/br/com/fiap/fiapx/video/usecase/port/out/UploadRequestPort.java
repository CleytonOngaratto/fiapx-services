package br.com.fiap.fiapx.video.usecase.port.out;

import java.util.Optional;
import java.util.UUID;

public interface UploadRequestPort {

    Optional<UUID> videoIdFor(String ownerId, String idempotencyKey);

    void remember(String ownerId, String idempotencyKey, UUID videoId);
}
