package br.com.fiap.fiapx.processing.adapter.dto;

public record VideoProcessedMessage(String messageId,
                                    String videoId,
                                    String ownerId,
                                    String zipKey,
                                    int frameCount,
                                    long zipSizeBytes,
                                    String zipExpiresAt,
                                    String processedAt) {
}
