package br.com.fiap.fiapx.processing.adapter.dto;

public record VideoProcessingStartedMessage(String messageId,
                                            String videoId,
                                            String ownerId,
                                            String startedAt) {
}
