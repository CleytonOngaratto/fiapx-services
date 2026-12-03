package br.com.fiap.fiapx.video.domain.entity;

import java.util.EnumSet;
import java.util.Set;

public enum VideoStatus {
    AWAITING_UPLOAD,
    RECEIVED,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED;

    private static final Set<VideoStatus> TERMINAL = EnumSet.of(COMPLETED, FAILED);

    public boolean terminal() {
        return TERMINAL.contains(this);
    }

    public boolean canTransitionTo(VideoStatus target) {
        return switch (this) {
            case AWAITING_UPLOAD -> target == RECEIVED;
            case RECEIVED -> target == QUEUED;
            case QUEUED -> target == PROCESSING || target == COMPLETED || target == FAILED;
            case PROCESSING -> target == COMPLETED || target == FAILED;
            case COMPLETED, FAILED -> false;
        };
    }
}
