package br.com.fiap.fiapx.processing.usecase.port.out;

import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import java.nio.file.Path;

public interface FrameExtractorPort {

    VideoProbe probe(Path source);

    int extractFrames(Path source, Path outputDirectory);
}
