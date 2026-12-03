package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import br.com.fiap.fiapx.video.domain.entity.ZipNotAvailableException;
import br.com.fiap.fiapx.video.domain.entity.ZipNotReadyException;
import br.com.fiap.fiapx.video.usecase.port.in.GetZipDownloadUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.util.UUID;

public class GetZipDownloadInteractor implements GetZipDownloadUseCase {

    private final VideoRepositoryPort videos;
    private final ObjectStoragePort storage;

    public GetZipDownloadInteractor(VideoRepositoryPort videos, ObjectStoragePort storage) {
        this.videos = videos;
        this.storage = storage;
    }

    @Override
    public DownloadTicket execute(UUID videoId, String ownerId) {
        Video video = videos.findById(videoId)
                .orElseThrow(() -> new VideoNotFoundException(videoId));
        if (!video.ownedBy(ownerId)) {
            throw new VideoAccessDeniedException(videoId);
        }
        if (!video.downloadable()) {
            throw new ZipNotReadyException(videoId, video.status());
        }
        // A URL e assinada DEPOIS da checagem de posse e so se o objeto existe: a politica de
        // ciclo de vida apaga os zips, e assinar uma chave ausente devolveria 404 do S3 no
        // navegador em vez do 410 que a API promete.
        if (!storage.zipExists(video.zipKey())) {
            throw new ZipNotAvailableException(videoId);
        }

        ObjectStoragePort.PresignedDownload presigned = storage.presignZipDownload(video.zipKey());
        return new DownloadTicket(presigned.url(), presigned.expiresInSeconds());
    }
}
