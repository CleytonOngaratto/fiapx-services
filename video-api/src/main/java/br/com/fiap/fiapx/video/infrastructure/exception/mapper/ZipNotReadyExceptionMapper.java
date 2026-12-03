package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import br.com.fiap.fiapx.video.domain.entity.ZipNotReadyException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class ZipNotReadyExceptionMapper implements ExceptionMapper<ZipNotReadyException> {

    @Override
    public Response toResponse(ZipNotReadyException exception) {
        return Response.status(409)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "zip_not_ready", "message", exception.getMessage()))
                .build();
    }
}
