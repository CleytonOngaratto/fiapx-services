package br.com.fiap.fiapx.identity.adapter.controller;

import br.com.fiap.fiapx.identity.adapter.dto.LoginRequest;
import br.com.fiap.fiapx.identity.adapter.dto.RegisterRequest;
import br.com.fiap.fiapx.identity.adapter.presenter.TokenResponse;
import br.com.fiap.fiapx.identity.adapter.presenter.UserResponse;
import br.com.fiap.fiapx.identity.usecase.port.in.AuthenticateUserUseCase;
import br.com.fiap.fiapx.identity.usecase.port.in.RegisterUserUseCase;
import jakarta.annotation.security.PermitAll;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Path("/auth")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
@Tag(name = "auth")
public class AuthResource {

    private final RegisterUserUseCase registerUser;
    private final AuthenticateUserUseCase authenticateUser;

    public AuthResource(RegisterUserUseCase registerUser, AuthenticateUserUseCase authenticateUser) {
        this.registerUser = registerUser;
        this.authenticateUser = authenticateUser;
    }

    @POST
    @Path("/register")
    @Transactional
    @APIResponse(responseCode = "201", description = "usuario criado",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @APIResponse(responseCode = "400", description = "campo ausente, email invalido ou senha curta")
    @APIResponse(responseCode = "409", description = "username ja existe")
    public Response register(@Valid RegisterRequest body) {
        UserResponse created = UserResponse.from(registerUser.execute(
                new RegisterUserUseCase.Command(body.username(), body.email(), body.password())));

        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @POST
    @Path("/login")
    @Transactional
    @APIResponse(responseCode = "200", description = "token de acesso",
            content = @Content(schema = @Schema(implementation = TokenResponse.class)))
    @APIResponse(responseCode = "400", description = "campo ausente")
    @APIResponse(responseCode = "401", description = "usuario ou senha invalidos")
    public Response login(@Valid LoginRequest body) {
        return Response.ok(TokenResponse.from(authenticateUser.execute(
                new AuthenticateUserUseCase.Command(body.username(), body.password())))).build();
    }
}
