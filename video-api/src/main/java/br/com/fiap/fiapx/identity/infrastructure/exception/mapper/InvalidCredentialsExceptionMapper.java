package br.com.fiap.fiapx.identity.infrastructure.exception.mapper;

import br.com.fiap.fiapx.identity.domain.entity.InvalidCredentialsException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class InvalidCredentialsExceptionMapper implements ExceptionMapper<InvalidCredentialsException> {

    @Override
    public Response toResponse(InvalidCredentialsException exception) {
        return Response.status(401)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "unauthorized", "message", exception.getMessage()))
                .build();
    }
}
