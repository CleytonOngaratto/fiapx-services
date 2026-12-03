package br.com.fiap.fiapx.processing.adapter.dto;

public record VideoSubmittedMessage(String messageId,
                                    String videoId,
                                    String ownerId,
                                    String sourceKey,
                                    String submittedAt) {
}
