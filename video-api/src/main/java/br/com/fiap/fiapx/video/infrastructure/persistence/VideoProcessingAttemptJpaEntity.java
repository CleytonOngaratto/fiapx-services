package br.com.fiap.fiapx.video.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "video_processing_attempt")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class VideoProcessingAttemptJpaEntity {

    @Id
    private UUID id;

    @Column(name = "video_id", nullable = false)
    private UUID videoId;

    @Column(name = "message_id", nullable = false)
    private String messageId;

    @Column(name = "event", nullable = false)
    private String event;

    @Column(name = "error_code")
    private String errorCode;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;
}
