package br.com.fiap.fiapx.video.domain.entity;

import java.util.UUID;

public class ZipNotAvailableException extends RuntimeException {

    public ZipNotAvailableException(UUID videoId) {
        super("o zip do video %s nao esta mais disponivel".formatted(videoId));
    }
}
