package br.com.fiap.fiapx.notification.domain.entity;

import java.util.Map;

public final class FailureReason {

    // O notifier NAO depende do enum do video-processor: a dependencia entre os artefatos e
    // proibida pelo enforcer, e um codigo novo do worker tem de cair no texto generico em vez
    // de derrubar a notificacao do RF5.
    private static final Map<String, String> DESCRIPTIONS = Map.of(
            "NOT_A_VIDEO", "O arquivo enviado nao contem uma trilha de video.",
            "TOO_LONG", "O video excede a duracao maxima aceita para processamento.",
            "DOWNLOAD_FAILED", "Nao foi possivel ler o arquivo enviado no armazenamento.",
            "EXTRACTION_FAILED", "A extracao dos quadros do video falhou.",
            "ARCHIVE_FAILED", "Os quadros foram extraidos, mas a compactacao falhou.",
            "UPLOAD_FAILED", "O pacote de quadros nao pudo ser gravado no armazenamento.",
            "RETRIES_EXHAUSTED", "O processamento falhou em todas as tentativas permitidas.");

    private static final String UNKNOWN = "O processamento falhou por um erro inesperado.";

    private FailureReason() {}

    public static String describe(String errorCode) {
        return errorCode == null ? UNKNOWN : DESCRIPTIONS.getOrDefault(errorCode, UNKNOWN);
    }
}
