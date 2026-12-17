package br.com.fiap.fiapx.processing.adapter.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoSubmittedMessage(String messageId,
                                    String videoId,
                                    String ownerId,
                                    String sourceKey,
                                    String recipientEmail,
                                    String submittedAt) {
}
