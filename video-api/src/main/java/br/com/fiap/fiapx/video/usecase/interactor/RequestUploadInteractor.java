package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoFile;
import br.com.fiap.fiapx.video.usecase.port.in.RequestUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

public class RequestUploadInteractor implements RequestUploadUseCase {

    private final ObjectStoragePort storage;
    private final VideoRepositoryPort videos;
    private final Clock clock;

    public RequestUploadInteractor(ObjectStoragePort storage, VideoRepositoryPort videos, Clock clock) {
        this.storage = storage;
        this.videos = videos;
        this.clock = clock;
    }

    @Override
    public UploadTicket execute(Command command) {
        UUID videoId = UUID.randomUUID();
        String objectKey = VideoFile.sourceKey(command.ownerId(), videoId, command.filename());

        ObjectStoragePort.PresignedUpload presigned =
                storage.presignUpload(objectKey, command.contentType());

        Instant now = Instant.now(clock);
        videos.save(Video.awaitingUpload(videoId, command.ownerId(), command.filename(),
                command.contentType(), objectKey, now));

        return new UploadTicket(videoId, objectKey, presigned.url(), presigned.expiresInSeconds());
    }
}
