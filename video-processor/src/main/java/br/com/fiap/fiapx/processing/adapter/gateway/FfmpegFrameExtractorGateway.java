package br.com.fiap.fiapx.processing.adapter.gateway;

import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.infrastructure.process.ProcessOutcome;
import br.com.fiap.fiapx.processing.infrastructure.process.ProcessRunner;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.stream.Stream;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class FfmpegFrameExtractorGateway implements FrameExtractorPort {

    private final ProcessRunner runner;
    private final ObjectMapper objectMapper;
    private final String ffmpegBinary;
    private final String ffprobeBinary;
    private final int compressionLevel;
    private final Duration probeTimeout;
    private final Duration extractTimeout;

    public FfmpegFrameExtractorGateway(
            ProcessRunner runner,
            ObjectMapper objectMapper,
            @ConfigProperty(name = "fiapx.ffmpeg.bin") String ffmpegBinary,
            @ConfigProperty(name = "fiapx.ffprobe.bin") String ffprobeBinary,
            @ConfigProperty(name = "fiapx.ffmpeg.compression-level") int compressionLevel,
            @ConfigProperty(name = "fiapx.ffmpeg.probe-timeout") Duration probeTimeout,
            @ConfigProperty(name = "fiapx.ffmpeg.extract-timeout") Duration extractTimeout) {
        this.runner = runner;
        this.objectMapper = objectMapper;
        this.ffmpegBinary = ffmpegBinary;
        this.ffprobeBinary = ffprobeBinary;
        this.compressionLevel = compressionLevel;
        this.probeTimeout = probeTimeout;
        this.extractTimeout = extractTimeout;
    }

    @Override
    public VideoProbe probe(Path source) {
        ProcessOutcome outcome = runner.run(FfmpegCommands.probe(ffprobeBinary, source), probeTimeout);
        if (outcome.failed()) {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO,
                    "ffprobe falhou: " + outcome.stderr().strip());
        }
        return parseProbe(outcome.stdout());
    }

    @Override
    public int extractFrames(Path source, Path outputDirectory) {
        createDirectory(outputDirectory);
        ProcessOutcome outcome = runner.run(
                FfmpegCommands.extract(ffmpegBinary, source, outputDirectory, compressionLevel),
                extractTimeout);
        if (outcome.failed()) {
            throw new ProcessingException(ProcessingErrorCode.EXTRACTION_FAILED,
                    "ffmpeg falhou: " + outcome.stderr().strip());
        }
        int frames = countFrames(outputDirectory);
        if (frames == 0) {
            throw new ProcessingException(ProcessingErrorCode.EXTRACTION_FAILED,
                    "ffmpeg terminou sem gerar quadros");
        }
        return frames;
    }

    private VideoProbe parseProbe(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode streams = root.path("streams");
            boolean hasVideo = streams.isArray() && !streams.isEmpty()
                    && "video".equals(streams.get(0).path("codec_type").asText());
            int width = hasVideo ? streams.get(0).path("width").asInt() : 0;
            int height = hasVideo ? streams.get(0).path("height").asInt() : 0;
            double duration = root.path("format").path("duration").asDouble(0);
            return new VideoProbe(width, height, duration, hasVideo);
        } catch (IOException e) {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO,
                    "saida do ffprobe ilegivel", e);
        }
    }

    private void createDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private int countFrames(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return (int) files.filter(p -> p.getFileName().toString().endsWith(".png")).count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
