package br.com.fiap.fiapx.video.usecase.port.in;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.util.UUID;

public interface CompleteUploadUseCase {

    Video complete(UUID videoId, String ownerId, String recipientEmail);
}
