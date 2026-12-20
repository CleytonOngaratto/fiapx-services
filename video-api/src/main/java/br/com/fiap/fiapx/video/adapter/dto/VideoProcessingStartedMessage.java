package br.com.fiap.fiapx.video.adapter.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoProcessingStartedMessage(String messageId,
                                            String videoId,
                                            String ownerId,
                                            String startedAt) {
}
