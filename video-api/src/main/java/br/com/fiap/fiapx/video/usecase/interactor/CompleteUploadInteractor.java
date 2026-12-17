package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import br.com.fiap.fiapx.video.usecase.port.in.CompleteUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.EventSerializerPort;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.video.usecase.port.out.OutboxPort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class CompleteUploadInteractor implements CompleteUploadUseCase {

    public static final String SUBMITTED_ROUTING_KEY = "video.submitted";

    private final VideoRepositoryPort videos;
    private final ObjectStoragePort storage;
    private final OutboxPort outbox;
    private final EventSerializerPort serializer;
    private final Clock clock;

    public CompleteUploadInteractor(VideoRepositoryPort videos, ObjectStoragePort storage,
                                    OutboxPort outbox, EventSerializerPort serializer, Clock clock) {
        this.videos = videos;
        this.storage = storage;
        this.outbox = outbox;
        this.serializer = serializer;
        this.clock = clock;
    }

    @Override
    public Video complete(UUID videoId, String ownerId, String recipientEmail) {
        Video video = videos.findById(videoId)
                .orElseThrow(() -> new VideoNotFoundException(videoId));
        if (!video.ownedBy(ownerId)) {
            throw new VideoAccessDeniedException(videoId);
        }
        if (!storage.sourceExists(video.sourceKey())) {
            throw new IllegalArgumentException("nenhum objeto em " + video.sourceKey());
        }

        Instant now = Instant.now(clock);
        Video received = videos.save(video.uploadCompleted(now));

        // O evento nasce na MESMA transacao da transicao de estado. Publicar daqui direto no
        // broker seria dual-write: o 202 poderia mentir se o publish falhasse depois do commit.
        // LinkedHashMap e nao Map.of: o recipientEmail e nulo para token emitido antes do
        // claim existir, e Map.of rejeita valor nulo com NullPointerException.
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("messageId", UUID.randomUUID().toString());
        payload.put("videoId", videoId.toString());
        payload.put("ownerId", ownerId);
        payload.put("sourceKey", received.sourceKey());
        payload.put("recipientEmail", recipientEmail);
        payload.put("submittedAt", now.toString());
        outbox.enqueue(videoId, SUBMITTED_ROUTING_KEY, serializer.toJson(payload));

        return received;
    }
}
