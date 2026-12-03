package br.com.fiap.fiapx.video.usecase.port.in;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.util.List;

public interface ListVideosUseCase {

    List<Video> listOwnedBy(String ownerId);
}
