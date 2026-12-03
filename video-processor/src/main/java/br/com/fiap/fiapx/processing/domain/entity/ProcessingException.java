package br.com.fiap.fiapx.processing.domain.entity;

public class ProcessingException extends RuntimeException {

    private final transient ProcessingErrorCode errorCode;

    public ProcessingException(ProcessingErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ProcessingException(ProcessingErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ProcessingErrorCode errorCode() {
        return errorCode;
    }

    public boolean retryable() {
        return errorCode.retryable();
    }
}
