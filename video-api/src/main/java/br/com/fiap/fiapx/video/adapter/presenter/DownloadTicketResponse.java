package br.com.fiap.fiapx.video.adapter.presenter;

import br.com.fiap.fiapx.video.usecase.port.in.GetZipDownloadUseCase;

public record DownloadTicketResponse(String downloadUrl, int expiresInSeconds) {

    public static DownloadTicketResponse from(GetZipDownloadUseCase.DownloadTicket ticket) {
        return new DownloadTicketResponse(ticket.url(), ticket.expiresInSeconds());
    }
}
