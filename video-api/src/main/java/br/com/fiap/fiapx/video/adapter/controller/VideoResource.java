package br.com.fiap.fiapx.video.adapter.controller;

import br.com.fiap.fiapx.video.adapter.dto.RequestUploadRequest;
import br.com.fiap.fiapx.video.adapter.presenter.DownloadTicketResponse;
import br.com.fiap.fiapx.video.adapter.presenter.UploadTicketResponse;
import br.com.fiap.fiapx.video.adapter.presenter.VideoResponse;
import br.com.fiap.fiapx.video.usecase.port.in.CompleteUploadUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.GetZipDownloadUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.ListVideosUseCase;
import br.com.fiap.fiapx.video.usecase.port.in.RequestUploadUseCase;
import io.quarkus.security.Authenticated;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.UUID;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/videos")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
@Tag(name = "videos")
public class VideoResource {

    private final RequestUploadUseCase requestUpload;
    private final CompleteUploadUseCase completeUpload;
    private final ListVideosUseCase listVideos;
    private final GetZipDownloadUseCase getZipDownload;
    private final JsonWebToken token;

    public VideoResource(RequestUploadUseCase requestUpload,
                         CompleteUploadUseCase completeUpload,
                         ListVideosUseCase listVideos,
                         GetZipDownloadUseCase getZipDownload,
                         JsonWebToken token) {
        this.requestUpload = requestUpload;
        this.completeUpload = completeUpload;
        this.listVideos = listVideos;
        this.getZipDownload = getZipDownload;
        this.token = token;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @APIResponse(responseCode = "202", description = "upload autorizado",
            content = @Content(schema = @Schema(implementation = UploadTicketResponse.class)))
    @APIResponse(responseCode = "400", description = "formato nao suportado ou campo ausente")
    @APIResponse(responseCode = "401", description = "sem token, token expirado ou invalido")
    public Response request(@HeaderParam("Idempotency-Key") String idempotencyKey,
                            @Valid RequestUploadRequest body) {
        RequestUploadUseCase.UploadTicket ticket = requestUpload.execute(new RequestUploadUseCase.Command(
                ownerId(), body.filename(), body.contentType(), idempotencyKey));

        return Response.accepted(UploadTicketResponse.from(ticket))
                .location(URI.create("/videos/" + ticket.videoId()))
                .build();
    }

    @POST
    @Path("/{videoId}/complete")
    @Transactional
    @APIResponse(responseCode = "202", description = "upload confirmado e evento enfileirado",
            content = @Content(schema = @Schema(implementation = VideoResponse.class)))
    @APIResponse(responseCode = "400", description = "os bytes do video nao chegaram ao storage")
    @APIResponse(responseCode = "401", description = "sem token, token expirado ou invalido")
    @APIResponse(responseCode = "403", description = "video de outro usuario")
    @APIResponse(responseCode = "404", description = "video inexistente")
    @APIResponse(responseCode = "409", description = "video nao esta aguardando upload")
    public Response complete(@PathParam("videoId") UUID videoId) {
        return Response.accepted(
                VideoResponse.from(completeUpload.complete(videoId, ownerId(), recipientEmail())))
                .build();
    }

    @GET
    @Transactional
    @APIResponse(responseCode = "200", description = "videos do usuario, do mais novo para o mais antigo",
            content = @Content(schema = @Schema(type = SchemaType.ARRAY,
                    implementation = VideoResponse.class)))
    @APIResponse(responseCode = "401", description = "sem token, token expirado ou invalido")
    public Response list() {
        return Response.ok(VideoResponse.from(listVideos.listOwnedBy(ownerId()))).build();
    }

    @GET
    @Path("/{videoId}/download")
    @Transactional
    @APIResponse(responseCode = "200", description = "URL assinada do zip",
            content = @Content(schema = @Schema(implementation = DownloadTicketResponse.class)))
    @APIResponse(responseCode = "401", description = "sem token, token expirado ou invalido")
    @APIResponse(responseCode = "403", description = "zip de outro usuario")
    @APIResponse(responseCode = "404", description = "video inexistente")
    @APIResponse(responseCode = "409", description = "video ainda sem zip")
    @APIResponse(responseCode = "410", description = "zip apagado pela politica de ciclo de vida")
    public Response download(@PathParam("videoId") UUID videoId) {
        return Response.ok(DownloadTicketResponse.from(getZipDownload.execute(videoId, ownerId()))).build();
    }

    private String ownerId() {
        return token.getSubject();
    }

    private String recipientEmail() {
        return token.getClaim("email");
    }
}
