package br.com.fiap.fiapx.processing.infrastructure.messaging;

import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.DEAD_LETTER_QUEUE;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.FAILED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.PROCESSED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.SUBMITTED_KEY;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.SUBMITTED_QUEUE;
import static br.com.fiap.fiapx.processing.infrastructure.messaging.MessagingTopology.WORK_EXCHANGE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.processing.adapter.dto.VideoFailedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoProcessedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.GetResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

class VideoMessageHandlerRingTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final String PROCESSED_PROBE = "test.processed.probe";
    private static final String FAILED_PROBE = "test.failed.probe";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static RabbitMQContainer broker;
    private static Connection connection;

    private Channel channel;

    @BeforeAll
    static void startBroker() throws Exception {
        broker = new RabbitMQContainer(
                DockerImageName.parse("rabbitmq:4-management-alpine")
                        .asCompatibleSubstituteFor("rabbitmq"));
        broker.start();
        ConnectionFactory factory = new ConnectionFactory();
        factory.setUri(broker.getAmqpUrl());
        connection = factory.newConnection();
    }

    @AfterAll
    static void stopBroker() throws Exception {
        if (connection != null) {
            connection.close();
        }
        broker.stop();
    }

    @BeforeEach
    void freshTopology() throws Exception {
        channel = connection.createChannel();
        channel.confirmSelect();
        for (String queue : List.of(SUBMITTED_QUEUE, MessagingTopology.RETRY_QUEUE,
                DEAD_LETTER_QUEUE, PROCESSED_PROBE, FAILED_PROBE)) {
            channel.queueDelete(queue);
        }
        MessagingTopology.declare(channel, RETRY_DELAY);
        channel.queueDeclare(PROCESSED_PROBE, true, false, false, null);
        channel.queueBind(PROCESSED_PROBE, WORK_EXCHANGE, PROCESSED_KEY);
        channel.queueDeclare(FAILED_PROBE, true, false, false, null);
        channel.queueBind(FAILED_PROBE, WORK_EXCHANGE, FAILED_KEY);
        channel.basicQos(1);
    }

    @Test
    void retryable_failure_walks_the_whole_ring_and_then_reports_failure() throws Exception {
        List<Long> observedCounts = new CopyOnWriteArrayList<>();
        CountDownLatch reachedDlq = new CountDownLatch(1);
        ProcessVideoUseCase alwaysFails = command -> {
            throw new ProcessingException(ProcessingErrorCode.EXTRACTION_FAILED, "ffmpeg quebrou");
        };

        consumeWith(new VideoMessageHandler(alwaysFails, MAPPER, MAX_ATTEMPTS, CONFIRM_TIMEOUT),
                observedCounts, reachedDlq, MAX_ATTEMPTS + 1);
        publishSubmitted();

        assertTrue(reachedDlq.await(60, TimeUnit.SECONDS), "a mensagem nunca chegou na DLQ");
        assertEquals(List.of(0L, 1L, 2L, 3L), observedCounts,
                "o codigo de producao deve reproduzir o anel provado no spike 2");
        assertNotNull(awaitMessage(DEAD_LETTER_QUEUE), "corpo original deve estar na DLQ");

        VideoFailedMessage failed = read(FAILED_PROBE, VideoFailedMessage.class);
        assertEquals(MAX_ATTEMPTS, failed.attempts());
        assertEquals(0, channel.messageCount(SUBMITTED_QUEUE));
        assertEquals(0, channel.messageCount(MessagingTopology.RETRY_QUEUE));
    }

    @Test
    void permanent_failure_skips_the_ring_and_reports_immediately() throws Exception {
        List<Long> observedCounts = new CopyOnWriteArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        ProcessVideoUseCase notAVideo = command -> {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO, "sem stream de video");
        };

        consumeWith(new VideoMessageHandler(notAVideo, MAPPER, MAX_ATTEMPTS, CONFIRM_TIMEOUT),
                observedCounts, done, 1);
        publishSubmitted();

        assertTrue(done.await(30, TimeUnit.SECONDS), "a mensagem nunca foi finalizada");

        VideoFailedMessage failed = read(FAILED_PROBE, VideoFailedMessage.class);
        assertEquals(ProcessingErrorCode.NOT_A_VIDEO.name(), failed.errorCode());
        assertEquals(1, failed.attempts());
        assertNotNull(awaitMessage(DEAD_LETTER_QUEUE));
        assertEquals(List.of(0L), observedCounts, "erro permanente nao pode gastar o anel");
    }

    @Test
    void success_publishes_the_processed_event_and_acks() throws Exception {
        List<Long> observedCounts = new CopyOnWriteArrayList<>();
        CountDownLatch done = new CountDownLatch(1);
        ProcessVideoUseCase succeeds = command ->
                new ProcessVideoUseCase.Result("zips/rm368677/v1/frames.zip", 25, 10_485_760L, null, false);

        consumeWith(new VideoMessageHandler(succeeds, MAPPER, MAX_ATTEMPTS, CONFIRM_TIMEOUT),
                observedCounts, done, 1);
        publishSubmitted();

        assertTrue(done.await(30, TimeUnit.SECONDS), "a mensagem nunca foi confirmada");

        VideoProcessedMessage processed = read(PROCESSED_PROBE, VideoProcessedMessage.class);
        assertEquals("zips/rm368677/v1/frames.zip", processed.zipKey());
        assertEquals(25, processed.frameCount());
        assertEquals(10_485_760L, processed.zipSizeBytes());
        assertEquals(0, channel.messageCount(DEAD_LETTER_QUEUE));
        assertNull(channel.basicGet(FAILED_PROBE, true), "sucesso nao pode publicar falha");
    }

    // messageCount e RPC sincrono: chama-lo de dentro do DeliverCallback trava, porque a resposta
    // seria despachada na mesma thread do consumidor. O gatilho conta entregas, que e local.
    private void consumeWith(VideoMessageHandler handler, List<Long> observedCounts,
                             CountDownLatch finished, int expectedDeliveries) throws Exception {
        channel.basicConsume(SUBMITTED_QUEUE, false, (tag, delivery) -> {
            long rejected = DeliveryAttempts.rejectedCount(
                    delivery.getProperties().getHeaders(), SUBMITTED_QUEUE);
            observedCounts.add(rejected);
            handler.handle(channel, delivery);
            if (observedCounts.size() >= expectedDeliveries) {
                finished.countDown();
            }
        }, tag -> { });
    }

    private void publishSubmitted() throws Exception {
        VideoSubmittedMessage message = new VideoSubmittedMessage(
                "m-1", "v1", "rm368677", "videos/rm368677/v1/source.mp4",
                "aluno@fiapx.local", Instant.now().toString());
        channel.basicPublish(WORK_EXCHANGE, SUBMITTED_KEY, null,
                MAPPER.writeValueAsString(message).getBytes(StandardCharsets.UTF_8));
    }

    private GetResponse awaitMessage(String queue) throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            GetResponse response = channel.basicGet(queue, true);
            if (response != null) {
                return response;
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        return null;
    }

    private <T> T read(String queue, Class<T> type) throws Exception {
        GetResponse response = awaitMessage(queue);
        assertNotNull(response, "nada publicado em " + queue);
        return MAPPER.readValue(response.getBody(), type);
    }
}
