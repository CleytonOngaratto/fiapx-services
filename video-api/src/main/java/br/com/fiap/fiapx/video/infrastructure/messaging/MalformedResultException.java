package br.com.fiap.fiapx.video.infrastructure.messaging;

public class MalformedResultException extends RuntimeException {

    public MalformedResultException(String message) {
        super(message);
    }

    public MalformedResultException(String message, Throwable cause) {
        super(message, cause);
    }
}
