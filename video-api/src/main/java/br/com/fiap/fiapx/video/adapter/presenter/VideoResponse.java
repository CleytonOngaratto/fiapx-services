package br.com.fiap.fiapx.video.adapter.presenter;

import br.com.fiap.fiapx.video.domain.entity.Video;
import java.util.List;

public record VideoResponse(String videoId,
                            String filename,
                            String status,
                            String zipKey,
                            Integer frameCount,
                            Long zipSizeBytes,
                            String errorCode,
                            String errorMessage,
                            int attempts,
                            String createdAt,
                            String updatedAt) {

    public static VideoResponse from(Video video) {
        return new VideoResponse(
                video.id().toString(),
                video.filename(),
                video.status().name(),
                video.zipKey(),
                video.frameCount(),
                video.zipSizeBytes(),
                video.errorCode(),
                video.errorMessage(),
                video.attempts(),
                video.createdAt().toString(),
                video.updatedAt().toString());
    }

    public static List<VideoResponse> from(List<Video> videos) {
        return videos.stream().map(VideoResponse::from).toList();
    }
}
