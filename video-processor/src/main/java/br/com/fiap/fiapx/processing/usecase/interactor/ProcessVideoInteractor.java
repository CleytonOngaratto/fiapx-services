package br.com.fiap.fiapx.processing.usecase.interactor;

import br.com.fiap.fiapx.processing.domain.entity.ObjectKeys;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.domain.validator.SubmittedVideoValidator;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import br.com.fiap.fiapx.processing.usecase.port.out.ArchiverPort;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import br.com.fiap.fiapx.processing.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.processing.usecase.port.out.WorkspacePort;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

public class ProcessVideoInteractor implements ProcessVideoUseCase {

    private static final String ZIP_CONTENT_TYPE = "application/zip";

    private final ObjectStoragePort storage;
    private final FrameExtractorPort extractor;
    private final ArchiverPort archiver;
    private final WorkspacePort workspace;
    private final int maxDurationSeconds;

    public ProcessVideoInteractor(ObjectStoragePort storage,
                                  FrameExtractorPort extractor,
                                  ArchiverPort archiver,
                                  WorkspacePort workspace,
                                  int maxDurationSeconds) {
        this.storage = storage;
        this.extractor = extractor;
        this.archiver = archiver;
        this.workspace = workspace;
        this.maxDurationSeconds = maxDurationSeconds;
    }

    @Override
    public Result process(Command command) {
        String zipKey = ObjectKeys.zipKey(command.ownerId(), command.videoId());
        Optional<ObjectStoragePort.StoredArchive> stored = storage.describe(zipKey);
        if (stored.isPresent()) {
            ObjectStoragePort.StoredArchive existing = stored.get();
            return new Result(zipKey, existing.frameCount(), existing.sizeBytes(),
                    existing.expiresAt(), true);
        }

        Path root = workspace.create(command.videoId());
        try {
            Path source = root.resolve("source");
            Path frames = root.resolve("frames");
            Path archive = root.resolve("frames.zip");

            download(command.sourceKey(), source);
            VideoProbe probe = extractor.probe(source);
            SubmittedVideoValidator.validate(probe, maxDurationSeconds);

            int frameCount = extractor.extractFrames(source, frames);
            long zipSize = archiver.archive(frames, archive);
            Instant zipExpiresAt = upload(archive, zipKey, frameCount);

            return new Result(zipKey, frameCount, zipSize, zipExpiresAt, false);
        } finally {
            workspace.discard(root);
        }
    }

    private void download(String sourceKey, Path destination) {
        try {
            storage.download(sourceKey, destination);
        } catch (ProcessingException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ProcessingException(ProcessingErrorCode.DOWNLOAD_FAILED,
                    "falha ao baixar " + sourceKey, e);
        }
    }

    private Instant upload(Path archive, String zipKey, int frameCount) {
        try {
            return storage.upload(archive, zipKey, ZIP_CONTENT_TYPE, frameCount);
        } catch (ProcessingException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ProcessingException(ProcessingErrorCode.UPLOAD_FAILED,
                    "falha ao enviar " + zipKey, e);
        }
    }
}
