package br.com.fiap.fiapx.video.infrastructure.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.infrastructure.persistence.VideoJpaEntity;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VideoEntityMapperTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-03T12:00:30Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-14T00:00:00Z");
    private static final UUID ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");

    private final Video awaiting = Video.awaitingUpload(
            ID, "rm368677", "palestra.mp4", "video/mp4", "videos/rm368677/x/source.mp4", NOW);

    @Test
    void round_trips_a_video_without_losing_a_field() {
        Video completed = awaiting.uploadCompleted(NOW).queued(NOW)
                .processed("zips/rm368677/x/frames.zip", 25, 7_340_032L, EXPIRES_AT, LATER);

        Video back = VideoEntityMapper.toDomain(VideoEntityMapper.toEntity(completed));

        assertEquals(completed, back);
        assertEquals(EXPIRES_AT, back.zipExpiresAt());
    }

    @Test
    void round_trips_a_failed_video_with_its_error() {
        Video failed = awaiting.uploadCompleted(NOW).queued(NOW)
                .failed("NOT_A_VIDEO", "sem stream de video", 3, LATER);

        Video back = VideoEntityMapper.toDomain(VideoEntityMapper.toEntity(failed));

        assertEquals(failed, back);
        assertEquals(3, back.attempts());
        assertEquals("NOT_A_VIDEO", back.errorCode());
    }

    @Test
    void apply_updates_the_mutable_fields() {
        VideoJpaEntity entity = VideoEntityMapper.toEntity(awaiting);
        Video completed = awaiting.uploadCompleted(NOW).queued(NOW)
                .processed("zips/rm368677/x/frames.zip", 25, 1024L, null, LATER);

        VideoEntityMapper.apply(completed, entity);

        assertEquals(VideoStatus.COMPLETED, entity.getStatus());
        assertEquals("zips/rm368677/x/frames.zip", entity.getZipKey());
        assertEquals(25, entity.getFrameCount());
        assertEquals(1024L, entity.getZipSizeBytes());
        assertEquals(LATER, entity.getUpdatedAt());
        assertNull(entity.getErrorCode());
    }

    @Test
    void apply_never_writes_the_version_the_domain_carries() {
        VideoJpaEntity entity = VideoEntityMapper.toEntity(awaiting);
        entity.setVersion(7);
        Video stale = new Video(ID, "rm368677", "palestra.mp4", "video/mp4",
                "videos/rm368677/x/source.mp4", VideoStatus.RECEIVED, null, null, null, null,
                null, null, 0, 0, NOW, LATER);

        VideoEntityMapper.apply(stale, entity);

        assertEquals(7, entity.getVersion());
    }

    @Test
    void the_identity_fields_survive_the_entity() {
        VideoJpaEntity entity = VideoEntityMapper.toEntity(awaiting);

        assertEquals(ID, entity.getId());
        assertEquals("rm368677", entity.getOwnerId());
        assertEquals("palestra.mp4", entity.getFilename());
        assertEquals("video/mp4", entity.getContentType());
        assertEquals("videos/rm368677/x/source.mp4", entity.getSourceKey());
        assertEquals(VideoStatus.AWAITING_UPLOAD, entity.getStatus());
        assertEquals(NOW, entity.getCreatedAt());
    }
}
