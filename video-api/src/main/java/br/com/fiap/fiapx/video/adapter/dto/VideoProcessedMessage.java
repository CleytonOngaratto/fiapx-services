package br.com.fiap.fiapx.video.adapter.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoProcessedMessage(String messageId,
                                    String videoId,
                                    String ownerId,
                                    String zipKey,
                                    int frameCount,
                                    long zipSizeBytes,
                                    String zipExpiresAt,
                                    String processedAt) {
}
