package br.com.fiap.fiapx.processing.domain.entity;

public record VideoProbe(int width, int height, double durationSeconds, boolean hasVideoStream) {

    public int expectedFrameCount() {
        return (int) Math.floor(durationSeconds);
    }
}
