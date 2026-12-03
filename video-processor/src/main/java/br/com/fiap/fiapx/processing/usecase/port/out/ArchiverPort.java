package br.com.fiap.fiapx.processing.usecase.port.out;

import java.nio.file.Path;

public interface ArchiverPort {

    long archive(Path sourceDirectory, Path archiveFile);
}
