package br.com.fiap.fiapx.video.usecase.port.out;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VideoRepositoryPort {

    Video save(Video video);

    Optional<Video> findById(UUID videoId);

    Optional<Video> findForUpdate(UUID videoId);

    List<Video> findByOwner(String ownerId);
}
