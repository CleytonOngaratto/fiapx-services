package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.usecase.port.out.UploadRequestPort;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryUploadRequests implements UploadRequestPort {

    private final Map<List<String>, UUID> rows = new HashMap<>();

    @Override
    public Optional<UUID> videoIdFor(String ownerId, String idempotencyKey) {
        return Optional.ofNullable(rows.get(List.of(ownerId, idempotencyKey)));
    }

    @Override
    public void remember(String ownerId, String idempotencyKey, UUID videoId) {
        rows.put(List.of(ownerId, idempotencyKey), videoId);
    }

    int size() {
        return rows.size();
    }
}
