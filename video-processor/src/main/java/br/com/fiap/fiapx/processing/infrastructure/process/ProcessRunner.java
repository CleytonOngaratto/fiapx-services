package br.com.fiap.fiapx.processing.infrastructure.process;

import java.time.Duration;
import java.util.List;

public interface ProcessRunner {

    ProcessOutcome run(List<String> command, Duration timeout);
}
