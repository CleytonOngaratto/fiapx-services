package br.com.fiap.fiapx.processing.adapter.gateway;

import br.com.fiap.fiapx.processing.usecase.port.out.WorkspacePort;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class LocalWorkspaceGateway implements WorkspacePort {

    private static final Logger LOG = Logger.getLogger(LocalWorkspaceGateway.class);

    private final Path root;

    public LocalWorkspaceGateway(@ConfigProperty(name = "fiapx.processing.work-dir") String root) {
        this.root = Path.of(root);
    }

    @Override
    public Path create(String videoId) {
        try {
            return Files.createDirectories(root.resolve(videoId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void discard(Path workspace) {
        if (workspace == null || !Files.exists(workspace)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(workspace)) {
            paths.sorted(Comparator.reverseOrder()).forEach(this::deleteQuietly);
        } catch (IOException e) {
            LOG.warnf("nao foi possivel limpar %s: %s", workspace, e.getMessage());
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOG.debugf("falha ao remover %s: %s", path, e.getMessage());
        }
    }
}
