package br.com.fiap.fiapx.notification.infrastructure.messaging;

public class MalformedFailureException extends RuntimeException {

    public MalformedFailureException(String message, Throwable cause) {
        super(message, cause);
    }
}
