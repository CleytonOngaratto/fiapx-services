package br.com.fiap.fiapx.video.infrastructure.mapper;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.infrastructure.persistence.VideoJpaEntity;

public final class VideoEntityMapper {

    private VideoEntityMapper() {}

    public static Video toDomain(VideoJpaEntity entity) {
        return new Video(
                entity.getId(),
                entity.getOwnerId(),
                entity.getFilename(),
                entity.getContentType(),
                entity.getSourceKey(),
                entity.getStatus(),
                entity.getZipKey(),
                entity.getFrameCount(),
                entity.getZipSizeBytes(),
                entity.getZipExpiresAt(),
                entity.getErrorCode(),
                entity.getErrorMessage(),
                entity.getAttempts(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    public static VideoJpaEntity toEntity(Video video) {
        return VideoJpaEntity.builder()
                .id(video.id())
                .ownerId(video.ownerId())
                .filename(video.filename())
                .contentType(video.contentType())
                .sourceKey(video.sourceKey())
                .status(video.status())
                .zipKey(video.zipKey())
                .frameCount(video.frameCount())
                .zipSizeBytes(video.zipSizeBytes())
                .zipExpiresAt(video.zipExpiresAt())
                .errorCode(video.errorCode())
                .errorMessage(video.errorMessage())
                .attempts(video.attempts())
                .createdAt(video.createdAt())
                .updatedAt(video.updatedAt())
                .build();
    }

    // `version` fica de fora de proposito: quem incrementa e o Hibernate no flush. Copiar o
    // valor que veio do dominio desarmaria o lock otimista em silencio.
    public static void apply(Video video, VideoJpaEntity entity) {
        entity.setStatus(video.status());
        entity.setZipKey(video.zipKey());
        entity.setFrameCount(video.frameCount());
        entity.setZipSizeBytes(video.zipSizeBytes());
        entity.setZipExpiresAt(video.zipExpiresAt());
        entity.setErrorCode(video.errorCode());
        entity.setErrorMessage(video.errorMessage());
        entity.setAttempts(video.attempts());
        entity.setUpdatedAt(video.updatedAt());
    }
}
