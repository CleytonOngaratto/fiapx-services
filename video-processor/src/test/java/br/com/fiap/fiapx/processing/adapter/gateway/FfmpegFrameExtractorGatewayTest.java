package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.infrastructure.process.ProcessOutcome;
import br.com.fiap.fiapx.processing.infrastructure.process.ProcessRunner;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FfmpegFrameExtractorGatewayTest {

    private static final String PROBE_JSON = """
            {"streams":[{"width":854,"height":480,"codec_type":"video"}],
             "format":{"duration":"25.000000"}}""";

    @TempDir
    Path tempDir;

    private FfmpegFrameExtractorGateway gatewayReturning(ProcessOutcome outcome) {
        ProcessRunner runner = (command, timeout) -> outcome;
        return new FfmpegFrameExtractorGateway(runner, new ObjectMapper(), "ffmpeg", "ffprobe", 1,
                Duration.ofSeconds(30), Duration.ofMinutes(10));
    }

    @Test
    void reads_dimensions_and_duration_from_ffprobe_json() {
        VideoProbe probe = gatewayReturning(new ProcessOutcome(0, PROBE_JSON, ""))
                .probe(tempDir.resolve("source"));

        assertEquals(854, probe.width());
        assertEquals(480, probe.height());
        assertEquals(25.0, probe.durationSeconds());
        assertTrue(probe.hasVideoStream());
    }

    @Test
    void reports_a_file_without_video_stream() {
        VideoProbe probe = gatewayReturning(new ProcessOutcome(0, "{\"streams\":[],\"format\":{}}", ""))
                .probe(tempDir.resolve("source"));

        assertFalse(probe.hasVideoStream());
        assertEquals(0, probe.width());
    }

    @Test
    void a_failing_ffprobe_means_the_input_is_not_a_video() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> gatewayReturning(new ProcessOutcome(1, "", "invalid data")).probe(tempDir));

        assertEquals(ProcessingErrorCode.NOT_A_VIDEO, error.errorCode());
    }

    @Test
    void unreadable_ffprobe_output_is_rejected() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> gatewayReturning(new ProcessOutcome(0, "nao e json", "")).probe(tempDir));

        assertEquals(ProcessingErrorCode.NOT_A_VIDEO, error.errorCode());
    }

    @Test
    void counts_the_png_files_ffmpeg_produced() throws IOException {
        Path out = tempDir.resolve("frames");
        ProcessRunner runner = (command, timeout) -> {
            writeFrames(out, 3);
            return new ProcessOutcome(0, "", "");
        };
        FfmpegFrameExtractorGateway gateway = new FfmpegFrameExtractorGateway(
                runner, new ObjectMapper(), "ffmpeg", "ffprobe", 1,
                Duration.ofSeconds(30), Duration.ofMinutes(10));

        assertEquals(3, gateway.extractFrames(tempDir.resolve("source"), out));
    }

    @Test
    void a_failing_ffmpeg_is_a_retryable_extraction_failure() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> gatewayReturning(new ProcessOutcome(1, "", "codec ruim"))
                        .extractFrames(tempDir.resolve("source"), tempDir.resolve("frames")));

        assertEquals(ProcessingErrorCode.EXTRACTION_FAILED, error.errorCode());
        assertTrue(error.retryable());
    }

    @Test
    void finishing_without_frames_is_a_failure_too() {
        ProcessingException error = assertThrows(ProcessingException.class,
                () -> gatewayReturning(new ProcessOutcome(0, "", ""))
                        .extractFrames(tempDir.resolve("source"), tempDir.resolve("frames")));

        assertEquals(ProcessingErrorCode.EXTRACTION_FAILED, error.errorCode());
    }

    private void writeFrames(Path directory, int count) {
        try {
            Files.createDirectories(directory);
            for (int i = 1; i <= count; i++) {
                Files.write(directory.resolve("frame_%04d.png".formatted(i)), List.of("x"));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
