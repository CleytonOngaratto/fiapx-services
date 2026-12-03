package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class VideoAccessDeniedExceptionMapper implements ExceptionMapper<VideoAccessDeniedException> {

    @Override
    public Response toResponse(VideoAccessDeniedException exception) {
        return Response.status(403)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "forbidden", "message", exception.getMessage()))
                .build();
    }
}
