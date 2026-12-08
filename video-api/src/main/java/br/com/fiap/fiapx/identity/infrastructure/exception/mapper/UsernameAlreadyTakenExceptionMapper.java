package br.com.fiap.fiapx.identity.infrastructure.exception.mapper;

import br.com.fiap.fiapx.identity.domain.entity.UsernameAlreadyTakenException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Map;

@Provider
public class UsernameAlreadyTakenExceptionMapper
        implements ExceptionMapper<UsernameAlreadyTakenException> {

    @Override
    public Response toResponse(UsernameAlreadyTakenException exception) {
        return Response.status(409)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "username_taken", "message", exception.getMessage()))
                .build();
    }
}
