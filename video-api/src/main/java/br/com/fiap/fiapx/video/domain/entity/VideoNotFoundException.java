package br.com.fiap.fiapx.video.domain.entity;

import java.util.UUID;

public class VideoNotFoundException extends RuntimeException {

    public VideoNotFoundException(UUID videoId) {
        super("video %s nao encontrado".formatted(videoId));
    }
}
