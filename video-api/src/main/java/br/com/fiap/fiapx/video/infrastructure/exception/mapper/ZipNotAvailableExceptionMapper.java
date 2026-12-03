package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import br.com.fiap.fiapx.video.domain.entity.ZipNotAvailableException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class ZipNotAvailableExceptionMapper implements ExceptionMapper<ZipNotAvailableException> {

    @Override
    public Response toResponse(ZipNotAvailableException exception) {
        return Response.status(410)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "zip_gone", "message", exception.getMessage()))
                .build();
    }
}
