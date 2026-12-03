package br.com.fiap.fiapx.processing.domain.entity;

public final class ObjectKeys {

    private ObjectKeys() {
    }

    public static String zipKey(String ownerId, String videoId) {
        if (ownerId == null || ownerId.isBlank()) {
            throw new IllegalArgumentException("ownerId obrigatorio");
        }
        if (videoId == null || videoId.isBlank()) {
            throw new IllegalArgumentException("videoId obrigatorio");
        }
        return "zips/%s/%s/frames.zip".formatted(ownerId, videoId);
    }
}
