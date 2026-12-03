package br.com.fiap.fiapx.processing.adapter.gateway;

import java.nio.file.Path;
import java.util.List;

public final class FfmpegCommands {

    static final String FRAME_PATTERN = "frame_%04d.png";

    private FfmpegCommands() {
    }

    public static List<String> probe(String ffprobeBinary, Path source) {
        return List.of(ffprobeBinary,
                "-v", "error",
                "-select_streams", "v:0",
                "-show_entries", "stream=width,height,codec_type",
                "-show_entries", "format=duration",
                "-of", "json",
                source.toString());
    }

    // -threads 1 e -filter_threads 1 sao obrigatorios: com -threads 0 cada pod usa os 4 nucleos
    // e tres pods saturam a maquina inteira, o HPA pede mais replicas e nada desce.
    public static List<String> extract(String ffmpegBinary, Path source, Path outputDirectory,
                                       int compressionLevel) {
        return List.of(ffmpegBinary,
                "-nostdin",
                "-hide_banner",
                "-loglevel", "error",
                "-y",
                "-i", source.toString(),
                "-vf", "fps=1",
                "-threads", "1",
                "-filter_threads", "1",
                "-compression_level", String.valueOf(compressionLevel),
                outputDirectory.resolve(FRAME_PATTERN).toString());
    }
}
