package br.com.fiap.fiapx.video.infrastructure.messaging;

import static br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology.FAILED_KEY;
import static br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology.RESULTS_DEAD_LETTER_QUEUE;
import static br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology.RESULTS_QUEUE;
import static br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology.RESULTS_RETRY_QUEUE;
import static br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology.WORK_EXCHANGE;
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

class ResultsRetryRingTest {

    // Espelha a declaracao do notifier, que o video-api nao pode importar. Se um dos dois mudar
    // sem o outro, e este teste que para de provar o que diz provar.
    private static final String NOTIFIER_QUEUE = "video.failed.notifications";

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final byte[] BODY =
            "{\"messageId\":\"m-1\"}".getBytes(StandardCharsets.UTF_8);

    private static RabbitMQContainer broker;
    private static Connection connection;

    private Channel channel;
    private VideoResultDispatcher dispatcher;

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
        for (String queue : List.of(RESULTS_QUEUE, RESULTS_RETRY_QUEUE,
                RESULTS_DEAD_LETTER_QUEUE, NOTIFIER_QUEUE)) {
            channel.queueDelete(queue);
        }
        MessagingTopology.declare(channel, RETRY_DELAY);
        channel.queueDeclare(NOTIFIER_QUEUE, true, false, false, null);
        channel.queueBind(NOTIFIER_QUEUE, WORK_EXCHANGE, FAILED_KEY);
        channel.confirmSelect();
        dispatcher = new VideoResultDispatcher(MAX_ATTEMPTS, CONFIRM_TIMEOUT);
    }

    @Test
    void a_failed_result_comes_back_from_the_ring_still_carrying_its_original_routing_key()
            throws Exception {
        publishResult();

        GetResponse first = take(RESULTS_QUEUE);
        assertNotNull(first);
        dispatcher.retryOrDeadLetter(channel, asDelivery(first));

        assertEquals(1, channel.messageCount(RESULTS_RETRY_QUEUE));
        assertEquals(0, channel.messageCount(RESULTS_QUEUE));

        GetResponse back = await(RESULTS_QUEUE);
        assertNotNull(back, "a mensagem nao voltou do anel");

        // A chave do envelope vira o NOME DA FILA, prova de que a volta passou pelo exchange
        // default; o header e o que mantem o switch do handler funcionando.
        assertEquals(RESULTS_QUEUE, back.getEnvelope().getRoutingKey());
        assertEquals(FAILED_KEY, VideoResultDispatcher.routingKey(asDelivery(back)));
    }

    @Test
    void the_ring_never_puts_a_second_copy_in_the_notifier_queue() throws Exception {
        publishResult();
        assertEquals(1, channel.messageCount(NOTIFIER_QUEUE));
        channel.basicGet(NOTIFIER_QUEUE, true);
        assertEquals(0, channel.messageCount(NOTIFIER_QUEUE));

        dispatcher.retryOrDeadLetter(channel, asDelivery(take(RESULTS_QUEUE)));
        assertNotNull(await(RESULTS_QUEUE), "a mensagem nao voltou do anel");

        assertEquals(0, channel.messageCount(NOTIFIER_QUEUE),
                "a volta do anel mandou um segundo e-mail do RF5");
    }

    @Test
    void a_result_that_keeps_failing_lands_in_the_dead_letter_queue() throws Exception {
        publishResult();

        GetResponse current = take(RESULTS_QUEUE);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            assertNotNull(current, "a volta " + (attempt - 1) + " nao chegou");
            dispatcher.retryOrDeadLetter(channel, asDelivery(current));
            current = attempt < MAX_ATTEMPTS ? await(RESULTS_QUEUE) : null;
        }

        assertEquals(1, channel.messageCount(RESULTS_DEAD_LETTER_QUEUE));
        assertEquals(0, channel.messageCount(RESULTS_QUEUE));
        assertEquals(0, channel.messageCount(RESULTS_RETRY_QUEUE));
    }

    @Test
    void a_malformed_result_goes_to_the_dead_letter_queue_with_its_body_intact() throws Exception {
        publishResult();

        dispatcher.deadLetter(channel, asDelivery(take(RESULTS_QUEUE)));

        assertEquals(0, channel.messageCount(RESULTS_QUEUE));
        assertEquals(0, channel.messageCount(RESULTS_RETRY_QUEUE),
                "corpo ilegivel nao melhora numa segunda leitura e nao deve entrar no anel");
        assertEquals(1, channel.messageCount(RESULTS_DEAD_LETTER_QUEUE));

        GetResponse dead = take(RESULTS_DEAD_LETTER_QUEUE);
        assertNotNull(dead, "a mensagem malformada se perdeu");
        assertArrayEquals(BODY, dead.getBody());
    }

    private void publishResult() throws Exception {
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
