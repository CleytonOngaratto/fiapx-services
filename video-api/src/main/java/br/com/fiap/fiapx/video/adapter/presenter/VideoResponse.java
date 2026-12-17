package br.com.fiap.fiapx.video.adapter.presenter;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.usecase.port.in.ListVideosUseCase.Listed;
import java.time.Instant;
import java.util.List;

public record VideoResponse(String videoId,
                            String filename,
                            String status,
                            String zipKey,
                            Integer frameCount,
                            Long zipSizeBytes,
                            String zipExpiresAt,
                            Integer framesDone,
                            Integer framesTotal,
                            String errorCode,
                            String errorMessage,
                            int attempts,
                            String createdAt,
                            String updatedAt) {

    public static VideoResponse from(Video video) {
        return from(Listed.withoutProgress(video));
    }

    public static VideoResponse from(Listed listed) {
        Video video = listed.video();
        return new VideoResponse(
                video.id().toString(),
                video.filename(),
                video.status().name(),
                video.zipKey(),
                video.frameCount(),
                video.zipSizeBytes(),
                text(video.zipExpiresAt()),
                listed.framesDone(),
                listed.framesTotal(),
                video.errorCode(),
                video.errorMessage(),
                video.attempts(),
                video.createdAt().toString(),
                video.updatedAt().toString());
    }

    public static List<VideoResponse> from(List<Listed> listed) {
        return listed.stream().map(VideoResponse::from).toList();
    }

    private static String text(Instant value) {
        return value == null ? null : value.toString();
    }
}
