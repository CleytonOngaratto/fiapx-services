package br.com.fiap.fiapx.processing.infrastructure.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

// Usa o proprio java em vez de ffmpeg: o binario estatico do ffmpeg e Linux, entao um teste
// que dependesse dele nao rodaria nesta maquina Windows e a cobertura cairia so aqui.
class SystemProcessRunnerTest {

    private static final String JAVA =
            Path.of(System.getProperty("java.home"), "bin", "java").toString();

    private final SystemProcessRunner runner = new SystemProcessRunner();

    @Test
    void captures_exit_code_and_output_of_a_real_process() {
        ProcessOutcome outcome = runner.run(List.of(JAVA, "-version"), Duration.ofSeconds(60));

        assertEquals(0, outcome.exitCode());
        assertFalse(outcome.failed());
        assertTrue(outcome.stderr().contains("version"), "java -version escreve no stderr");
    }

    @Test
    void reports_a_non_zero_exit_code() {
        ProcessOutcome outcome = runner.run(
                List.of(JAVA, "--opcao-que-nao-existe"), Duration.ofSeconds(60));

        assertTrue(outcome.failed());
    }

    @Test
    void an_unknown_binary_fails_loudly() {
        assertThrows(UncheckedIOException.class,
                () -> runner.run(List.of("binario-que-nao-existe-123"), Duration.ofSeconds(5)));
    }
}
