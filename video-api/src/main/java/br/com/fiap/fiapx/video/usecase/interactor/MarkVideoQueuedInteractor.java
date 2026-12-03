package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.usecase.port.in.MarkVideoQueuedUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class MarkVideoQueuedInteractor implements MarkVideoQueuedUseCase {

    private final VideoRepositoryPort videos;
    private final Clock clock;

    public MarkVideoQueuedInteractor(VideoRepositoryPort videos, Clock clock) {
        this.videos = videos;
        this.clock = clock;
    }

    @Override
    public void markQueued(UUID videoId) {
        Optional<Video> found = videos.findForUpdate(videoId);
        if (found.isEmpty() || !found.get().canTransitionTo(VideoStatus.QUEUED)) {
            return;
        }
        videos.save(found.get().queued(Instant.now(clock)));
    }
}
