package br.com.fiap.fiapx.video.domain.entity;

import java.util.UUID;

public class ZipNotReadyException extends RuntimeException {

    public ZipNotReadyException(UUID videoId, VideoStatus status) {
        super("video %s esta em %s e ainda nao tem zip".formatted(videoId, status));
    }
}
