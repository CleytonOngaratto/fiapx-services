package br.com.fiap.fiapx.notification.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.Envelope;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class VideoFailedDispatcherTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final long DELIVERY_TAG = 9L;
    private static final byte[] BODY = "{}".getBytes(StandardCharsets.UTF_8);

    private final Channel channel = mock(Channel.class);
    private final VideoFailedDispatcher dispatcher =
            new VideoFailedDispatcher(MAX_ATTEMPTS, CONFIRM_TIMEOUT);

    @Test
    void sends_the_first_failure_to_the_retry_queue_naming_it_as_the_routing_key() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(null));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.NOTIFICATIONS_RETRY_QUEUE),
                any(AMQP.BasicProperties.class), eq(BODY));
    }

    // A video.results do video-api esta amarrada a esta MESMA chave video.failed: republicar no
    // WORK_EXCHANGE faria a API reaplicar a falha a cada volta do anel.
    @Test
    void never_republishes_through_the_work_exchange() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(null));

        verify(channel, never()).basicPublish(eq(MessagingTopology.WORK_EXCHANGE), anyString(),
                any(), any(byte[].class));
    }

    @Test
    void counts_the_attempt_in_its_own_header_because_x_death_does_not_see_this_ring()
            throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(null));

        assertEquals(1L, publishedProperties().getHeaders()
                .get(VideoFailedDispatcher.ATTEMPTS_HEADER));
    }

    @Test
    void sends_the_exhausted_delivery_to_the_dead_letter_queue() throws Exception {
        Map<String, Object> headers =
                Map.of(VideoFailedDispatcher.ATTEMPTS_HEADER, (long) MAX_ATTEMPTS - 1);

        dispatcher.retryOrDeadLetter(channel, delivery(headers));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.NOTIFICATIONS_DEAD_LETTER_QUEUE),
                any(AMQP.BasicProperties.class), eq(BODY));
    }

    @Test
    void waits_for_the_broker_confirm_before_acking_the_republished_delivery() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(null));

        InOrder order = inOrder(channel);
        order.verify(channel).basicPublish(anyString(), anyString(),
                any(AMQP.BasicProperties.class), any(byte[].class));
        order.verify(channel).waitForConfirmsOrDie(CONFIRM_TIMEOUT.toMillis());
        order.verify(channel).basicAck(DELIVERY_TAG, false);
    }

    @Test
    void does_not_ack_when_the_broker_never_confirms_the_republish() throws Exception {
        doThrow(new TimeoutException("sem confirm")).when(channel).waitForConfirmsOrDie(anyLong());

        assertThrows(IllegalStateException.class,
                () -> dispatcher.retryOrDeadLetter(channel, delivery(null)));

        verify(channel, never()).basicAck(anyLong(), eq(false));
    }

    @Test
    void handles_a_delivery_published_without_properties() throws Exception {
        Delivery bare = new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                        MessagingTopology.FAILED_KEY),
                null, BODY);

        dispatcher.retryOrDeadLetter(channel, bare);

        assertEquals(1L, publishedProperties().getHeaders()
                .get(VideoFailedDispatcher.ATTEMPTS_HEADER));
    }

    @Test
    void sends_a_malformed_delivery_straight_to_the_dead_letter_queue() throws Exception {
        dispatcher.deadLetter(channel, delivery(null));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.NOTIFICATIONS_DEAD_LETTER_QUEUE),
                any(AMQP.BasicProperties.class), eq(BODY));
        verify(channel, never()).basicPublish(anyString(),
                eq(MessagingTopology.NOTIFICATIONS_RETRY_QUEUE), any(), any(byte[].class));
    }

    @Test
    void does_not_ack_a_malformed_delivery_the_broker_never_confirmed() throws Exception {
        doThrow(new TimeoutException("sem confirm")).when(channel).waitForConfirmsOrDie(anyLong());

        assertThrows(IllegalStateException.class,
                () -> dispatcher.deadLetter(channel, delivery(null)));

        verify(channel, never()).basicAck(anyLong(), eq(false));
    }

    private AMQP.BasicProperties publishedProperties() throws Exception {
        ArgumentCaptor<AMQP.BasicProperties> captor =
                ArgumentCaptor.forClass(AMQP.BasicProperties.class);
        verify(channel).basicPublish(anyString(), anyString(), captor.capture(),
                any(byte[].class));
        return captor.getValue();
    }

    private Delivery delivery(Map<String, Object> headers) {
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .contentType("application/json")
                .deliveryMode(2)
                .headers(headers)
                .build();
        return new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                        MessagingTopology.FAILED_KEY),
                properties, BODY);
    }
}
