package br.com.fiap.fiapx.video.usecase.port.in;

import java.util.UUID;

public interface GetZipDownloadUseCase {

    DownloadTicket execute(UUID videoId, String ownerId);

    record DownloadTicket(String url, int expiresInSeconds) {}
}
