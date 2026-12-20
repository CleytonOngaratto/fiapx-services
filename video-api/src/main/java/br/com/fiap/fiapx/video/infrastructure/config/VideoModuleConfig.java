package br.com.fiap.fiapx.video.infrastructure.config;

import br.com.fiap.fiapx.video.usecase.interactor.ApplyProcessingResultInteractor;
import br.com.fiap.fiapx.video.usecase.interactor.CompleteUploadInteractor;
import br.com.fiap.fiapx.video.usecase.interactor.GetZipDownloadInteractor;
import br.com.fiap.fiapx.video.usecase.interactor.ListVideosInteractor;
import br.com.fiap.fiapx.video.usecase.interactor.MarkVideoQueuedInteractor;
import br.com.fiap.fiapx.video.usecase.interactor.RequestUploadInteractor;
import br.com.fiap.fiapx.video.usecase.port.in.ApplyProcessingResultUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.CompleteUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.GetZipDownloadUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.ListVideosUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.MarkVideoQueuedUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.RequestUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.EventSerializerPort;
import br.com.fiap.fiapx.video.usecase.port.out.InboxPort;
import br.com.fiap.fiapx.video.usecase.port.out.ProcessingAttemptPort;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.video.usecase.port.out.OutboxPort;
import br.com.fiap.fiapx.video.usecase.port.out.UploadRequestPort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;

@ApplicationScoped
public class VideoModuleConfig {

    @Produces
    @ApplicationScoped
    public RequestUploadUseCase requestUpload(ObjectStoragePort storage,
                                              VideoRepositoryPort videos,
                                              UploadRequestPort uploads,
                                              Clock clock) {
        return new RequestUploadInteractor(storage, videos, uploads, clock);
    }

    @Produces
    @ApplicationScoped
    public CompleteUploadUseCase completeUpload(VideoRepositoryPort videos,
                                                ObjectStoragePort storage,
                                                OutboxPort outbox,
                                                EventSerializerPort serializer,
                                                Clock clock) {
        return new CompleteUploadInteractor(videos, storage, outbox, serializer, clock);
    }

    @Produces
    @ApplicationScoped
    public ListVideosUseCase listVideos(VideoRepositoryPort videos) {
        return new ListVideosInteractor(videos);
    }

    @Produces
    @ApplicationScoped
    public GetZipDownloadUseCase getZipDownload(VideoRepositoryPort videos, ObjectStoragePort storage) {
        return new GetZipDownloadInteractor(videos, storage);
    }

    @Produces
    @ApplicationScoped
    public MarkVideoQueuedUseCase markVideoQueued(VideoRepositoryPort videos, Clock clock) {
        return new MarkVideoQueuedInteractor(videos, clock);
    }

    @Produces
    @ApplicationScoped
    public ApplyProcessingResultUseCase applyProcessingResult(VideoRepositoryPort videos,
                                                              InboxPort inbox,
                                                              ProcessingAttemptPort attemptTrail,
                                                              Clock clock) {
        return new ApplyProcessingResultInteractor(videos, inbox, attemptTrail, clock);
    }
}
