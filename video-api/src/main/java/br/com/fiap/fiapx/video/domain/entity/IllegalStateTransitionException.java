package br.com.fiap.fiapx.video.domain.entity;

import java.util.UUID;

public class IllegalStateTransitionException extends RuntimeException {

    public IllegalStateTransitionException(UUID videoId, VideoStatus from, VideoStatus to) {
        super("video %s nao pode ir de %s para %s".formatted(videoId, from, to));
    }
}
