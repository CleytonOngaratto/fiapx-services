package br.com.fiap.fiapx.processing.usecase.port.out;

import java.nio.file.Path;

public interface WorkspacePort {

    Path create(String videoId);

    void discard(Path workspace);
}
