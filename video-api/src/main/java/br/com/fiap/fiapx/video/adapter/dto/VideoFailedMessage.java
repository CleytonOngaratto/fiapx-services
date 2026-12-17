package br.com.fiap.fiapx.video.adapter.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

// Tolerar campo desconhecido e contrato, nao preferencia: o worker publica recipientEmail no
// video.failed para o notifier, e a API consome a MESMA chave. Sem isto, toda falha viraria
// malformada no dia em que o produtor acrescentasse um campo.
@JsonIgnoreProperties(ignoreUnknown = true)
public record VideoFailedMessage(String messageId,
                                 String videoId,
                                 String ownerId,
                                 String errorCode,
                                 String errorMessage,
                                 long attempts,
                                 String failedAt) {
}
