package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.usecase.port.in.ApplyProcessingResultUseCase;
import br.com.fiap.fiapx.video.usecase.port.out.InboxPort;
import br.com.fiap.fiapx.video.usecase.port.out.ProcessingAttemptPort;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public class ApplyProcessingResultInteractor implements ApplyProcessingResultUseCase {

    private final VideoRepositoryPort videos;
    private final InboxPort inbox;
    private final ProcessingAttemptPort attemptTrail;
    private final Clock clock;

    public ApplyProcessingResultInteractor(VideoRepositoryPort videos, InboxPort inbox,
                                          ProcessingAttemptPort attemptTrail, Clock clock) {
        this.videos = videos;
        this.inbox = inbox;
        this.attemptTrail = attemptTrail;
        this.clock = clock;
    }

    @Override
    public void applyStarted(Started started) {
        apply(started.messageId(), started.videoId(), VideoStatus.PROCESSING,
                video -> attemptTrail.record(
                        ProcessingAttemptPort.Attempt.started(video.id(), started.messageId())),
                video -> video.processingStarted(Instant.now(clock)));
    }

    @Override
    public void applyProcessed(Processed processed) {
        apply(processed.messageId(), processed.videoId(), VideoStatus.COMPLETED, video ->
                video.processed(processed.zipKey(), processed.frameCount(), processed.zipSizeBytes(),
                        processed.zipExpiresAt(), Instant.now(clock)));
    }

    @Override
    public void applyFailed(String messageId, UUID videoId, String errorCode,
                            String errorMessage, int attempts) {
        apply(messageId, videoId, VideoStatus.FAILED,
                video -> attemptTrail.record(
                        ProcessingAttemptPort.Attempt.failed(video.id(), messageId, errorCode)),
                video -> video.failed(errorCode, errorMessage, attempts, Instant.now(clock)));
    }

    private void apply(String messageId, UUID videoId, VideoStatus target, Transition transition) {
        apply(messageId, videoId, target, video -> { }, transition);
    }

    // Dedup por messageId NAO protege contra entrega fora de ordem: com retry e DLQ um
    // VideoProcessed pode chegar depois de um VideoFailed. Por isso sao os dois mecanismos.
    // A transicao invalida e ignorada, nunca lancada: excecao aqui envenenaria a fila.
    //
    // A tentativa e gravada DEPOIS do dedup e ANTES da guarda, de proposito: ela e trilha de
    // auditoria do que o worker relatou, nao espelho do estado. Um evento atrasado, cuja transicao
    // e recusada, ainda e evidencia de que a tentativa aconteceu.
    private void apply(String messageId, UUID videoId, VideoStatus target,
                       Consumer<Video> onAttempt, Transition transition) {
        if (inbox.alreadyHandled(messageId)) {
            return;
        }
        Optional<Video> found = videos.findForUpdate(videoId);
        if (found.isEmpty()) {
            return;
        }
        inbox.record(messageId);
        Video video = found.get();
        onAttempt.accept(video);
        if (!video.canTransitionTo(target)) {
            return;
        }
        videos.save(transition.apply(video));
    }

    @FunctionalInterface
    private interface Transition {
        Video apply(Video video);
    }
}
