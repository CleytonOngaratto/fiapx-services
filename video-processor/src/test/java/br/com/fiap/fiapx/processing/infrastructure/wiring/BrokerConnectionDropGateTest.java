package br.com.fiap.fiapx.processing.infrastructure.wiring;

import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.DEAD_LETTER_QUEUE;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.PROCESSED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.PROCESSING_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.RETRY_QUEUE;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.SUBMITTED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.SUBMITTED_QUEUE;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.WORK_EXCHANGE;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessingStartedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.VideoProbe;
import br.com.fiap.fiapx.processing.usecase.port.out.FrameExtractorPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.GetResponse;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

// Este e o portao do B3 no build, e o nome diz o que ele mede de verdade: o broker derruba a
// CONEXAO do worker, nao o processo. Matar o pod e a etapa E, em cluster. A traducao do portao:
// aqui se mede "20 video.processed com 20 zipKey distintos e DLQ em 0"; COMPLETED == 20 e estado
// do video-api, e a ponte video.processed -> COMPLETED tem prova propria em
// ApplyProcessingResultInteractorTest.
@QuarkusTest
@QuarkusTestResource(BrokerAndStorageResource.class)
class BrokerConnectionDropGateTest {

    private static final int VIDEOS = 20;
    private static final int DROP_AFTER = 3;
    private static final Duration DEADLINE = Duration.ofSeconds(60);
    private static final Duration POLL = Duration.ofMillis(200);
    private static final String WORKER_CONNECTION = "video-processor";
    private static final String PROCESSED_PROBE = "gate.processed.probe";
    private static final String PROCESSING_PROBE = "gate.processing.probe";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @ConfigProperty(name = "fiapx.test.broker.management-url")
    String managementUrl;

    @ConfigProperty(name = "fiapx.rabbitmq.host")
    String brokerHost;

    @ConfigProperty(name = "fiapx.rabbitmq.port")
    int brokerPort;

    @ConfigProperty(name = "fiapx.rabbitmq.username")
    String brokerUser;

    @ConfigProperty(name = "fiapx.rabbitmq.password")
    String brokerPassword;

    @Inject
    S3Client s3;

    @InjectMock
    FrameExtractorPort extractor;

    @Test
    void every_video_is_processed_once_even_when_the_broker_drops_the_worker_connection()
            throws Exception {
        extractOneFramePerCall();
        String run = "gate-" + System.currentTimeMillis();
        List<String> videoIds = seedSourceObjects(run);

        // Conexao PROPRIA, nome proprio: o DELETE derruba a do worker, e se a sonda estivesse
        // nessa mesma conexao o basicGet seguinte morreria em AlreadyClosedException. O portao
        // viraria intermitente, e o que ele mediria seria o instrumento, nao o worker.
        try (Connection probe = probeConnection();
                Channel channel = probe.createChannel()) {
            declareProbes(channel);
            publishSubmitted(channel, videoIds);

            Set<String> processing = new HashSet<>();
            Set<String> processedZipKeys = new HashSet<>();
            Set<String> processedVideoIds = new HashSet<>();
            boolean dropped = false;
            long until = System.nanoTime() + DEADLINE.toNanos();

            while (processedVideoIds.size() < VIDEOS && System.nanoTime() < until) {
                drainProcessing(channel, processing);
                drainProcessed(channel, processedVideoIds, processedZipKeys);
                if (!dropped && processedVideoIds.size() >= DROP_AFTER) {
                    dropTheWorkerConnection();
                    dropped = true;
                }
                TimeUnit.MILLISECONDS.sleep(POLL.toMillis());
            }
            drainProcessing(channel, processing);
            drainProcessed(channel, processedVideoIds, processedZipKeys);

            int deadLettered = messageCount(channel, DEAD_LETTER_QUEUE);
            String report = "filas: %s=%d %s=%d %s=%d | processing=%d processed=%d"
                    .formatted(SUBMITTED_QUEUE, messageCount(channel, SUBMITTED_QUEUE),
                            RETRY_QUEUE, messageCount(channel, RETRY_QUEUE),
                            DEAD_LETTER_QUEUE, deadLettered,
                            processing.size(), processedVideoIds.size());

            assertTrue(dropped,
                    "a conexao do worker nunca foi derrubada: o portao nao mediu reentrega. "
                            + report);
            assertEquals(VIDEOS, processedVideoIds.size(),
                    "nem todos os videos foram processados. " + report);
            assertEquals(VIDEOS, processedZipKeys.size(),
                    "dois videos compartilharam zipKey. " + report);
            assertEquals(VIDEOS, processing.size(),
                    "nem todo video anunciou o inicio do processamento. " + report);
            assertEquals(0, deadLettered, "a DLQ recebeu mensagem. " + report);
        }
    }

    private void extractOneFramePerCall() {
        when(extractor.probe(any())).thenReturn(new VideoProbe(854, 480, 25.0, true));
        when(extractor.extractFrames(any(), any())).thenAnswer(invocation -> {
            Path outputDirectory = invocation.getArgument(1);
            Files.createDirectories(outputDirectory);
            Files.writeString(outputDirectory.resolve("frame_0001.png"), "quadro-1");
            return 1;
        });
    }

    private List<String> seedSourceObjects(String run) {
        List<String> videoIds = new ArrayList<>();
        for (int index = 0; index < VIDEOS; index++) {
            String videoId = "%s-%02d".formatted(run, index);
            videoIds.add(videoId);
            s3.putObject(PutObjectRequest.builder()
                            .bucket("fiapx-videos")
                            .key(sourceKeyOf(videoId))
                            .build(),
                    RequestBody.fromString("bytes-do-video-" + index));
        }
        return videoIds;
    }

    private static String sourceKeyOf(String videoId) {
        return "videos/rm368677/%s/source.mp4".formatted(videoId);
    }

    private Connection probeConnection() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(brokerHost);
        factory.setPort(brokerPort);
        factory.setUsername(brokerUser);
        factory.setPassword(brokerPassword);
        return factory.newConnection("gate-probe");
    }

    private static void declareProbes(Channel channel) throws Exception {
        declareProbe(channel, PROCESSED_PROBE, PROCESSED_KEY);
        declareProbe(channel, PROCESSING_PROBE, PROCESSING_KEY);
    }

    // Exclusiva, nao so autoDelete: autoDelete apaga a fila quando o ULTIMO CONSUMIDOR cancela, e
    // basicGet nao e consumidor — a sonda sobreviveria ao teste e seguiria juntando resultado.
    // Exclusiva morre com a conexao da sonda, que e o fim do try-with-resources.
    private static void declareProbe(Channel channel, String queue, String key) throws Exception {
        channel.queueDeclare(queue, false, true, true, null);
        channel.queueBind(queue, WORK_EXCHANGE, key);
    }

    private static void publishSubmitted(Channel channel, List<String> videoIds) throws Exception {
        for (String videoId : videoIds) {
            VideoSubmittedMessage message = new VideoSubmittedMessage(
                    "m-" + videoId, videoId, "rm368677", sourceKeyOf(videoId),
                    "aluno@fiapx.local", Instant.now().toString());
            channel.basicPublish(WORK_EXCHANGE, SUBMITTED_KEY, null,
                    MAPPER.writeValueAsString(message).getBytes(UTF_8));
        }
    }

    private static void drainProcessing(Channel channel, Set<String> processing) throws Exception {
        for (GetResponse response = channel.basicGet(PROCESSING_PROBE, true); response != null;
                response = channel.basicGet(PROCESSING_PROBE, true)) {
            processing.add(MAPPER.readValue(response.getBody(),
                    VideoProcessingStartedMessage.class).videoId());
        }
    }

    private static void drainProcessed(Channel channel, Set<String> videoIds, Set<String> zipKeys)
            throws Exception {
        for (GetResponse response = channel.basicGet(PROCESSED_PROBE, true); response != null;
                response = channel.basicGet(PROCESSED_PROBE, true)) {
            VideoProcessedMessage event =
                    MAPPER.readValue(response.getBody(), VideoProcessedMessage.class);
            videoIds.add(event.videoId());
            zipKeys.add(event.zipKey());
        }
    }

    private void dropTheWorkerConnection() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        HttpResponse<String> listed = http.send(management("/api/connections").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, listed.statusCode(), "a API de gerencia do broker nao respondeu");

        String name = workerConnectionName(listed.body());
        HttpResponse<String> killed = http.send(
                management("/api/connections/" + encode(name)).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(killed.statusCode() == 204 || killed.statusCode() == 200,
                "o broker recusou derrubar a conexao: " + killed.statusCode() + " "
                        + killed.body());
    }

    private HttpRequest.Builder management(String path) {
        String credentials = Base64.getEncoder()
                .encodeToString((brokerUser + ":" + brokerPassword).getBytes(UTF_8));
        return HttpRequest.newBuilder()
                .uri(URI.create(managementUrl + path))
                .header("Authorization", "Basic " + credentials);
    }

    // O {name} do DELETE e o campo `name` da conexao, que traz espacos e `->`. URLEncoder grava
    // espaco como `+`, que em segmento de caminho nao e espaco: sem a troca o broker devolve 404.
    private static String encode(String name) {
        return URLEncoder.encode(name, UTF_8).replace("+", "%20");
    }

    private static String workerConnectionName(String body) throws Exception {
        for (JsonNode connection : MAPPER.readTree(body)) {
            JsonNode named = connection.path("client_properties").path("connection_name");
            if (WORKER_CONNECTION.equals(named.asText(null))) {
                return connection.path("name").asText();
            }
        }
        throw new AssertionError("nenhuma conexao chamada " + WORKER_CONNECTION + " no broker: "
                + body);
    }

    private static int messageCount(Channel channel, String queue) throws Exception {
        return channel.queueDeclarePassive(queue).getMessageCount();
    }
}
