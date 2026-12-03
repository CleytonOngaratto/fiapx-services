package br.com.fiap.fiapx.processing.infrastructure.process;

public record ProcessOutcome(int exitCode, String stdout, String stderr) {

    public boolean failed() {
        return exitCode != 0;
    }
}
