package br.com.fiap.fiapx.video.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "inbox_message")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class InboxJpaEntity {

    @Id
    @Column(name = "message_id")
    private String messageId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;
}
