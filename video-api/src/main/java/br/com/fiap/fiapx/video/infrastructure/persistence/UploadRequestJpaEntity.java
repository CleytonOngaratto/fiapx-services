package br.com.fiap.fiapx.video.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "upload_request")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadRequestJpaEntity {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private String ownerId;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "video_id", nullable = false)
    private UUID videoId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
