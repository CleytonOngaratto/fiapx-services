package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class FfmpegCommandsTest {

    @Test
    void probe_asks_only_for_what_the_domain_needs() {
        List<String> command = FfmpegCommands.probe("ffprobe", Path.of("/tmp/source"));

        assertEquals("ffprobe", command.get(0));
        assertTrue(command.containsAll(List.of("-select_streams", "v:0", "-of", "json")));
        assertTrue(command.contains("stream=width,height,codec_type"));
        assertTrue(command.contains("format=duration"));
    }

    @Test
    void extraction_pins_one_thread_and_the_configured_compression() {
        List<String> command = FfmpegCommands.extract("ffmpeg", Path.of("/tmp/s"), Path.of("/tmp/out"), 1);

        assertEquals(List.of("-threads", "1"),
                command.subList(command.indexOf("-threads"), command.indexOf("-threads") + 2));
        assertEquals("1", command.get(command.indexOf("-filter_threads") + 1));
        assertEquals("1", command.get(command.indexOf("-compression_level") + 1));
        assertEquals(List.of("-vf", "fps=1"),
                command.subList(command.indexOf("-vf"), command.indexOf("-vf") + 2));
        assertTrue(command.get(command.size() - 1).endsWith(FfmpegCommands.FRAME_PATTERN));
    }
}
