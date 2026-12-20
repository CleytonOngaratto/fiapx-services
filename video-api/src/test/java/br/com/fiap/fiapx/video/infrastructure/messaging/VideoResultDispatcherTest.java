package br.com.fiap.fiapx.video.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import com.rabbitmq.client.impl.LongStringHelper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

class VideoResultDispatcherTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final long DELIVERY_TAG = 11L;
    private static final byte[] BODY = "{}".getBytes(StandardCharsets.UTF_8);

    private final Channel channel = mock(Channel.class);
    private final VideoResultDispatcher dispatcher =
            new VideoResultDispatcher(MAX_ATTEMPTS, CONFIRM_TIMEOUT);

    @Test
    void sends_the_first_failure_to_the_retry_queue_naming_it_as_the_routing_key() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.RESULTS_RETRY_QUEUE), any(AMQP.BasicProperties.class),
                eq(BODY));
    }

    // A fila do notifier esta amarrada ao WORK_EXCHANGE com a MESMA chave video.failed: uma
    // republicacao ali mandaria um segundo e-mail do RF5 a cada volta do anel.
    @Test
    void never_republishes_through_the_work_exchange() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.FAILED_KEY, null));

        verify(channel, never()).basicPublish(eq(MessagingTopology.WORK_EXCHANGE), anyString(),
                any(), any(byte[].class));
    }

    @Test
    void counts_the_attempt_in_its_own_header_because_x_death_does_not_see_this_ring()
            throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null));

        assertEquals(1L, publishedProperties().getHeaders()
                .get(VideoResultDispatcher.ATTEMPTS_HEADER));
    }

    @Test
    void keeps_the_original_routing_key_so_the_handler_still_recognizes_it() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null));

        assertEquals(MessagingTopology.PROCESSED_KEY, publishedProperties().getHeaders()
                .get(VideoResultDispatcher.ROUTING_KEY_HEADER));
    }

    @Test
    void does_not_overwrite_the_original_routing_key_on_a_later_round() throws Exception {
        Map<String, Object> headers = Map.of(
                VideoResultDispatcher.ATTEMPTS_HEADER, 1L,
                VideoResultDispatcher.ROUTING_KEY_HEADER, MessagingTopology.FAILED_KEY);

        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.RESULTS_QUEUE, headers));

        assertEquals(MessagingTopology.FAILED_KEY, publishedProperties().getHeaders()
                .get(VideoResultDispatcher.ROUTING_KEY_HEADER));
    }

    @Test
    void sends_the_exhausted_delivery_to_the_dead_letter_queue() throws Exception {
        Map<String, Object> headers =
                Map.of(VideoResultDispatcher.ATTEMPTS_HEADER, (long) MAX_ATTEMPTS - 1);

        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.RESULTS_QUEUE, headers));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.RESULTS_DEAD_LETTER_QUEUE),
                any(AMQP.BasicProperties.class), eq(BODY));
    }

    @Test
    void sends_a_malformed_delivery_straight_to_the_dead_letter_queue() throws Exception {
        dispatcher.deadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null));

        verify(channel).basicPublish(eq(MessagingTopology.DEFAULT_EXCHANGE),
                eq(MessagingTopology.RESULTS_DEAD_LETTER_QUEUE),
                any(AMQP.BasicProperties.class), eq(BODY));
        verify(channel, never()).basicPublish(anyString(),
                eq(MessagingTopology.RESULTS_RETRY_QUEUE), any(), any(byte[].class));
    }

    @Test
    void does_not_ack_a_malformed_delivery_the_broker_never_confirmed() throws Exception {
        doThrow(new TimeoutException("sem confirm")).when(channel).waitForConfirmsOrDie(anyLong());

        assertThrows(IllegalStateException.class, () ->
                dispatcher.deadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null)));

        verify(channel, never()).basicAck(anyLong(), eq(false));
    }

    @Test
    void waits_for_the_broker_confirm_before_acking_the_republished_delivery() throws Exception {
        dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null));

        InOrder order = inOrder(channel);
        order.verify(channel).basicPublish(anyString(), anyString(),
                any(AMQP.BasicProperties.class), any(byte[].class));
        order.verify(channel).waitForConfirmsOrDie(CONFIRM_TIMEOUT.toMillis());
        order.verify(channel).basicAck(DELIVERY_TAG, false);
    }

    @Test
    void does_not_ack_when_the_broker_never_confirms_the_republish() throws Exception {
        doThrow(new TimeoutException("sem confirm")).when(channel).waitForConfirmsOrDie(anyLong());

        assertThrows(IllegalStateException.class, () ->
                dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null)));

        verify(channel, never()).basicAck(anyLong(), eq(false));
    }

    @Test
    void restores_the_interrupt_flag_when_the_confirm_wait_is_interrupted() throws Exception {
        doThrow(new InterruptedException("interrompido"))
                .when(channel).waitForConfirmsOrDie(anyLong());

        assertThrows(IllegalStateException.class, () ->
                dispatcher.retryOrDeadLetter(channel, delivery(MessagingTopology.PROCESSED_KEY, null)));

        assertTrue(Thread.interrupted(), "o flag de interrupcao foi engolido");
        verify(channel, never()).basicAck(anyLong(), eq(false));
    }

    @Test
    void falls_back_to_the_envelope_when_the_message_carries_no_headers() {
        Delivery delivery = new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                        MessagingTopology.PROCESSED_KEY),
                null, BODY);

        assertEquals(MessagingTopology.PROCESSED_KEY, VideoResultDispatcher.routingKey(delivery));
    }

    // O broker devolve header de texto como LongString: um cast para String estouraria aqui.
    @Test
    void reads_the_routing_key_header_as_the_long_string_the_broker_returns() {
        Map<String, Object> headers = Map.of(VideoResultDispatcher.ROUTING_KEY_HEADER,
                LongStringHelper.asLongString(MessagingTopology.FAILED_KEY));

        assertEquals(MessagingTopology.FAILED_KEY, VideoResultDispatcher.routingKey(
                delivery(MessagingTopology.RESULTS_QUEUE, headers)));
    }

    private AMQP.BasicProperties publishedProperties() throws Exception {
        ArgumentCaptor<AMQP.BasicProperties> captor =
                ArgumentCaptor.forClass(AMQP.BasicProperties.class);
        verify(channel).basicPublish(anyString(), anyString(), captor.capture(),
                any(byte[].class));
        return captor.getValue();
    }

    private Delivery delivery(String routingKey, Map<String, Object> headers) {
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .contentType("application/json")
                .deliveryMode(2)
                .headers(headers)
                .build();
        return new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE, routingKey),
                properties, BODY);
    }
}
