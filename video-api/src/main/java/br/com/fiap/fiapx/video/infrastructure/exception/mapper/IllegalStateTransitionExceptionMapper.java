package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import br.com.fiap.fiapx.video.domain.entity.IllegalStateTransitionException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class IllegalStateTransitionExceptionMapper implements ExceptionMapper<IllegalStateTransitionException> {

    @Override
    public Response toResponse(IllegalStateTransitionException exception) {
        return Response.status(409)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "illegal_state", "message", exception.getMessage()))
                .build();
    }
}
