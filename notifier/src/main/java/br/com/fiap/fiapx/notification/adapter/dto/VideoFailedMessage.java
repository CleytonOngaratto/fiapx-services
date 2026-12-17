package br.com.fiap.fiapx.notification.adapter.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoFailedMessage(String messageId,
                                 String videoId,
                                 String ownerId,
                                 String recipientEmail,
                                 String errorCode,
                                 String errorMessage,
                                 long attempts,
                                 String failedAt) {
}
