package br.com.fiap.fiapx.identity.usecase.port.in;

import br.com.fiap.fiapx.identity.domain.entity.User;

public interface RegisterUserUseCase {

    User execute(Command command);

    record Command(String username, String email, String password) {}
}
