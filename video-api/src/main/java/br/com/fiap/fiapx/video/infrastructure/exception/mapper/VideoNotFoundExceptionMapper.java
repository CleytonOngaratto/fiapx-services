package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class VideoNotFoundExceptionMapper implements ExceptionMapper<VideoNotFoundException> {

    @Override
    public Response toResponse(VideoNotFoundException exception) {
        return Response.status(404)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "not_found", "message", exception.getMessage()))
                .build();
    }
}
