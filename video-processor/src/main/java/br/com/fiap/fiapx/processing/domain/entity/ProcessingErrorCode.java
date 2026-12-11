package br.com.fiap.fiapx.processing.domain.entity;

public enum ProcessingErrorCode {
    NOT_A_VIDEO(false),
    TOO_LONG(false),
    DOWNLOAD_FAILED(true),
    EXTRACTION_FAILED(true),
    ARCHIVE_FAILED(true),
    UPLOAD_FAILED(true),
    RETRIES_EXHAUSTED(false);

    private final boolean retryable;

    ProcessingErrorCode(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
