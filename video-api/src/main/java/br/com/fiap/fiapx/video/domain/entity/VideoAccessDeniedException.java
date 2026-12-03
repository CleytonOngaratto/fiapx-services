package br.com.fiap.fiapx.video.domain.entity;

import java.util.UUID;

public class VideoAccessDeniedException extends RuntimeException {

    public VideoAccessDeniedException(UUID videoId) {
        super("video %s nao pertence a este usuario".formatted(videoId));
    }
}
