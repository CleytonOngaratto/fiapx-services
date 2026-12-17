package br.com.fiap.fiapx.processing.adapter.dto;

public record VideoFailedMessage(String messageId,
                                 String videoId,
                                 String ownerId,
                                 String recipientEmail,
                                 String errorCode,
                                 String errorMessage,
                                 long attempts,
                                 String failedAt) {
}
