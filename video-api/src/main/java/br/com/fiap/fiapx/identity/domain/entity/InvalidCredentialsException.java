package br.com.fiap.fiapx.identity.domain.entity;

public class InvalidCredentialsException extends RuntimeException {

    // A mensagem nao diz QUAL metade falhou, e nao e descuido: distinguir "usuario inexistente"
    // de "senha errada" entrega enumeracao de usuarios a quem so tem o endpoint de login.
    public InvalidCredentialsException() {
        super("usuario ou senha invalidos");
    }
}
