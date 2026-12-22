package br.com.fiap.fiapx.notification.infrastructure.messaging;

import static br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology.FAILED_KEY;
import static br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology.NOTIFICATIONS_DEAD_LETTER_QUEUE;
import static br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology.NOTIFICATIONS_QUEUE;
import static br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology.NOTIFICATIONS_RETRY_QUEUE;
import static br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology.WORK_EXCHANGE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.GetResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

class NotificationsRetryRingTest {

    // Espelha a fila do video-api, que o notifier nao pode importar. Ela esta amarrada a MESMA
    // chave video.failed: e isso que torna a volta pelo WORK_EXCHANGE um defeito.
    private static final String API_RESULTS_QUEUE = "video.results";

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final byte[] BODY =
            "{\"messageId\":\"m-1\"}".getBytes(StandardCharsets.UTF_8);

    private static RabbitMQContainer broker;
    private static Connection connection;

    private Channel channel;
    private VideoFailedDispatcher dispatcher;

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
        for (String queue : List.of(NOTIFICATIONS_QUEUE, NOTIFICATIONS_RETRY_QUEUE,
                NOTIFICATIONS_DEAD_LETTER_QUEUE, API_RESULTS_QUEUE)) {
            channel.queueDelete(queue);
        }
        MessagingTopology.declare(channel, RETRY_DELAY);
        channel.queueDeclare(API_RESULTS_QUEUE, true, false, false, null);
        channel.queueBind(API_RESULTS_QUEUE, WORK_EXCHANGE, FAILED_KEY);
        channel.confirmSelect();
        dispatcher = new VideoFailedDispatcher(MAX_ATTEMPTS, CONFIRM_TIMEOUT);
    }

    @Test
    void a_failed_notice_comes_back_from_the_ring_through_the_default_exchange() throws Exception {
        publishFailure();

        GetResponse first = take(NOTIFICATIONS_QUEUE);
        assertNotNull(first);
        dispatcher.retryOrDeadLetter(channel, asDelivery(first));

        assertEquals(1, channel.messageCount(NOTIFICATIONS_RETRY_QUEUE));
        assertEquals(0, channel.messageCount(NOTIFICATIONS_QUEUE));

        GetResponse back = await(NOTIFICATIONS_QUEUE);
        assertNotNull(back, "o aviso nao voltou do anel");
        assertEquals(NOTIFICATIONS_QUEUE, back.getEnvelope().getRoutingKey());
        assertEquals(1L, VideoFailedDispatcher.attempts(asDelivery(back)));
    }

    @Test
    void the_ring_never_puts_a_second_copy_in_the_api_results_queue() throws Exception {
        publishFailure();
        assertEquals(1, channel.messageCount(API_RESULTS_QUEUE));
        channel.basicGet(API_RESULTS_QUEUE, true);
        assertEquals(0, channel.messageCount(API_RESULTS_QUEUE));

        dispatcher.retryOrDeadLetter(channel, asDelivery(take(NOTIFICATIONS_QUEUE)));
        assertNotNull(await(NOTIFICATIONS_QUEUE), "o aviso nao voltou do anel");

        assertEquals(0, channel.messageCount(API_RESULTS_QUEUE),
                "a volta do anel fez a API reaplicar a falha");
    }

    @Test
    void a_notice_that_keeps_failing_lands_in_the_dead_letter_queue() throws Exception {
        publishFailure();

        GetResponse current = take(NOTIFICATIONS_QUEUE);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            assertNotNull(current, "a volta " + (attempt - 1) + " nao chegou");
            dispatcher.retryOrDeadLetter(channel, asDelivery(current));
            current = attempt < MAX_ATTEMPTS ? await(NOTIFICATIONS_QUEUE) : null;
        }

        assertEquals(1, channel.messageCount(NOTIFICATIONS_DEAD_LETTER_QUEUE));
        assertEquals(0, channel.messageCount(NOTIFICATIONS_QUEUE));
        assertEquals(0, channel.messageCount(NOTIFICATIONS_RETRY_QUEUE));
    }

    // O caminho que o consumidor seguia ate 2026-12-22 era basicAck: a DLQ ficava em zero porque a
    // mensagem sumia, nao porque nada falhou. Este teste reprova a volta daquele comportamento.
    @Test
    void a_malformed_notice_goes_to_the_dead_letter_queue_with_its_body_intact() throws Exception {
        publishFailure();

        dispatcher.deadLetter(channel, asDelivery(take(NOTIFICATIONS_QUEUE)));

        assertEquals(1, channel.messageCount(NOTIFICATIONS_DEAD_LETTER_QUEUE));
        assertEquals(0, channel.messageCount(NOTIFICATIONS_RETRY_QUEUE),
                "o corpo ilegivel entrou no anel em vez de ir direto a DLQ");
        assertEquals(0, channel.messageCount(NOTIFICATIONS_QUEUE));

        GetResponse dead = take(NOTIFICATIONS_DEAD_LETTER_QUEUE);
        assertNotNull(dead, "o aviso malformado nao chegou a DLQ");
        assertArrayEquals(BODY, dead.getBody());
    }

    private void publishFailure() throws Exception {
        channel.basicPublish(WORK_EXCHANGE, FAILED_KEY, new AMQP.BasicProperties.Builder()
                .contentType("application/json")
                .deliveryMode(2)
                .build(), BODY);
        channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT.toMillis());
    }

    private GetResponse take(String queue) throws Exception {
        return channel.basicGet(queue, false);
    }

    private GetResponse await(String queue) throws Exception {
        long deadline = System.nanoTime() + RETRY_DELAY.plusSeconds(10).toNanos();
        while (System.nanoTime() < deadline) {
            GetResponse response = take(queue);
            if (response != null) {
                return response;
            }
            Thread.sleep(100);
        }
        return null;
    }

    private Delivery asDelivery(GetResponse response) {
        return new Delivery(response.getEnvelope(), response.getProps(), response.getBody());
    }
}
