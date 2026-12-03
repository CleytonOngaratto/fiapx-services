package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.usecase.port.in.ListVideosUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.util.List;

public class ListVideosInteractor implements ListVideosUseCase {

    private final VideoRepositoryPort videos;

    public ListVideosInteractor(VideoRepositoryPort videos) {
        this.videos = videos;
    }

    @Override
    public List<Video> listOwnedBy(String ownerId) {
        return videos.findByOwner(ownerId);
    }
}
