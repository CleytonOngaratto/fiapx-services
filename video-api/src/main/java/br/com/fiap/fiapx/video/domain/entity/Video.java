package br.com.fiap.fiapx.video.domain.entity;

import java.time.Instant;
import java.util.UUID;

public record Video(UUID id,
                    String ownerId,
                    String filename,
                    String contentType,
                    String sourceKey,
                    VideoStatus status,
                    String zipKey,
                    Integer frameCount,
                    Long zipSizeBytes,
                    Instant zipExpiresAt,
                    String errorCode,
                    String errorMessage,
                    int attempts,
                    long version,
                    Instant createdAt,
                    Instant updatedAt) {

    public static Video awaitingUpload(UUID id, String ownerId, String filename,
                                       String contentType, String sourceKey, Instant now) {
        return new Video(id, ownerId, filename, contentType, sourceKey,
                VideoStatus.AWAITING_UPLOAD, null, null, null, null, null, null, 0, 0, now, now);
    }

    public Video uploadCompleted(Instant now) {
        return transitionedTo(VideoStatus.RECEIVED, now);
    }

    public Video queued(Instant now) {
        return transitionedTo(VideoStatus.QUEUED, now);
    }

    public Video processingStarted(Instant now) {
        return transitionedTo(VideoStatus.PROCESSING, now);
    }

    public Video processed(String zipKey, int frameCount, long zipSizeBytes,
                           Instant zipExpiresAt, Instant now) {
        Video next = transitionedTo(VideoStatus.COMPLETED, now);
        return new Video(next.id, next.ownerId, next.filename, next.contentType, next.sourceKey,
                next.status, zipKey, frameCount, zipSizeBytes, zipExpiresAt, null, null,
                next.attempts, next.version, next.createdAt, now);
    }

    public Video failed(String errorCode, String errorMessage, int attempts, Instant now) {
        Video next = transitionedTo(VideoStatus.FAILED, now);
        return new Video(next.id, next.ownerId, next.filename, next.contentType, next.sourceKey,
                next.status, next.zipKey, next.frameCount, next.zipSizeBytes, next.zipExpiresAt,
                errorCode, errorMessage, attempts, next.version, next.createdAt, now);
    }

    public boolean ownedBy(String candidate) {
        return ownerId.equals(candidate);
    }

    public boolean downloadable() {
        return status == VideoStatus.COMPLETED && zipKey != null;
    }

    public boolean canTransitionTo(VideoStatus target) {
        return status.canTransitionTo(target);
    }

    private Video transitionedTo(VideoStatus target, Instant now) {
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateTransitionException(id, status, target);
        }
        return new Video(id, ownerId, filename, contentType, sourceKey, target, zipKey,
                frameCount, zipSizeBytes, zipExpiresAt, errorCode, errorMessage, attempts,
                version, createdAt, now);
    }
}
