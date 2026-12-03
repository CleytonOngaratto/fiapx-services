package br.com.fiap.fiapx.processing.infrastructure.config;

import br.com.fiap.fiapx.processing.usecase.interactor.ProcessVideoInteractor;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import br.com.fiap.fiapx.processing.usecase.port.out.ArchiverPort;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import br.com.fiap.fiapx.processing.usecase.port.out.ObjectStoragePort;
import br.com.fiap.fiapx.processing.usecase.port.out.WorkspacePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import org.eclipse.microprofile.config.inject.ConfigProperty;

public class ProcessingModuleConfig {

    @Produces
    @ApplicationScoped
    public ProcessVideoUseCase processVideo(
            ObjectStoragePort storage,
            FrameExtractorPort extractor,
            ArchiverPort archiver,
            WorkspacePort workspace,
            @ConfigProperty(name = "fiapx.processing.max-duration-seconds") int maxDurationSeconds) {
        return new ProcessVideoInteractor(storage, extractor, archiver, workspace, maxDurationSeconds);
    }
}
