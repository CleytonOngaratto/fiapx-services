package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryVideoRepository implements VideoRepositoryPort {

    private final Map<UUID, Video> rows = new LinkedHashMap<>();

    @Override
    public Video save(Video video) {
        rows.put(video.id(), video);
        return video;
    }

    @Override
    public Optional<Video> findById(UUID videoId) {
        return Optional.ofNullable(rows.get(videoId));
    }

    @Override
    public Optional<Video> findForUpdate(UUID videoId) {
        return findById(videoId);
    }

    @Override
    public List<Video> findByOwner(String ownerId) {
        List<Video> owned = new ArrayList<>();
        rows.values().stream().filter(video -> video.ownedBy(ownerId)).forEach(owned::add);
        owned.sort(Comparator.comparing(Video::createdAt).reversed());
        return owned;
    }
}
