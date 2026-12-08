package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoFile;
import br.com.fiap.fiapx.video.usecase.port.in.RequestUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.video.usecase.port.out.UploadRequestPort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class RequestUploadInteractor implements RequestUploadUseCase {

    private final ObjectStoragePort storage;
    private final VideoRepositoryPort videos;
    private final UploadRequestPort uploads;
    private final Clock clock;

    public RequestUploadInteractor(ObjectStoragePort storage, VideoRepositoryPort videos,
                                   UploadRequestPort uploads, Clock clock) {
        this.storage = storage;
        this.videos = videos;
        this.uploads = uploads;
        this.clock = clock;
    }

    @Override
    public UploadTicket execute(Command command) {
        return idempotencyKeyOf(command)
                .flatMap(key -> uploads.videoIdFor(command.ownerId(), key))
                .flatMap(videos::findById)
                .map(this::ticketFor)
                .orElseGet(() -> newUpload(command));
    }

    private UploadTicket newUpload(Command command) {
        UUID videoId = UUID.randomUUID();
        String objectKey = VideoFile.sourceKey(command.ownerId(), videoId, command.filename());

        ObjectStoragePort.PresignedUpload presigned =
                storage.presignUpload(objectKey, command.contentType());

        Instant now = Instant.now(clock);
        videos.save(Video.awaitingUpload(videoId, command.ownerId(), command.filename(),
                command.contentType(), objectKey, now));
        idempotencyKeyOf(command)
                .ifPresent(key -> uploads.remember(command.ownerId(), key, videoId));

        return new UploadTicket(videoId, objectKey, presigned.url(), presigned.expiresInSeconds());
    }

    // A URL e assinada de novo, e nao reaproveitada: o retry do cliente so e util se vier com
    // uma URL que ainda viva, e a anterior pode ja ter passado do upload-ttl-seconds.
    private UploadTicket ticketFor(Video video) {
        ObjectStoragePort.PresignedUpload presigned =
                storage.presignUpload(video.sourceKey(), video.contentType());

        return new UploadTicket(video.id(), video.sourceKey(), presigned.url(),
                presigned.expiresInSeconds());
    }

    private Optional<String> idempotencyKeyOf(Command command) {
        return Optional.ofNullable(command.idempotencyKey()).filter(key -> !key.isBlank());
    }
}
