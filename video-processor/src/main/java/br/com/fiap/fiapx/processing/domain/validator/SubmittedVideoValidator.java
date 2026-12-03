package br.com.fiap.fiapx.processing.domain.validator;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;

public final class SubmittedVideoValidator {

    private SubmittedVideoValidator() {
    }

    public static void validate(VideoProbe probe, int maxDurationSeconds) {
        if (!probe.hasVideoStream()) {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO,
                    "arquivo nao contem stream de video");
        }
        if (probe.durationSeconds() <= 0) {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO,
                    "duracao invalida: " + probe.durationSeconds());
        }
        if (probe.durationSeconds() > maxDurationSeconds) {
            throw new ProcessingException(ProcessingErrorCode.TOO_LONG,
                    "duracao de %.1fs excede o limite de %ds".formatted(
                            probe.durationSeconds(), maxDurationSeconds));
        }
    }
}
