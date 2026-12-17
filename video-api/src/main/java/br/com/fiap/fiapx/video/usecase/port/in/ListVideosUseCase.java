package br.com.fiap.fiapx.video.usecase.port.in;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.util.List;

public interface ListVideosUseCase {

    List<Listed> listOwnedBy(String ownerId);

    // O progresso nao entra no Video: ele e best-effort e decorativo, e o status e que e
    // autoritativo. Carregá-lo no proprio agregado o transformaria em fonte de verdade.
    record Listed(Video video, Integer framesDone, Integer framesTotal) {

        public static Listed withoutProgress(Video video) {
            return new Listed(video, null, null);
        }
    }
}
