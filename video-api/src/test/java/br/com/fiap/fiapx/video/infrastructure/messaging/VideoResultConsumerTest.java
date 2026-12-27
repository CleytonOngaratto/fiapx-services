package br.com.fiap.fiapx.video.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.Envelope;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VideoResultConsumerTest {

    private static final long DELIVERY_TAG = 11L;
    private static final byte[] BODY = "{\"videoId\":\"v1\"}".getBytes(StandardCharsets.UTF_8);

    private final Channel channel = mock(Channel.class);
    private final VideoResultHandler handler = mock(VideoResultHandler.class);
    private final VideoResultDispatcher dispatcher = mock(VideoResultDispatcher.class);
    private final VideoResultConsumer consumer = new VideoResultConsumer();

    private final Delivery ringReturn = new Delivery(
            new Envelope(DELIVERY_TAG, false, MessagingTopology.DEFAULT_EXCHANGE,
                    MessagingTopology.RESULTS_RETRY_QUEUE),
            new AMQP.BasicProperties.Builder()
                    .headers(Map.of(VideoResultDispatcher.ROUTING_KEY_HEADER,
                            MessagingTopology.PROCESSED_KEY))
                    .build(),
            BODY);

    VideoResultConsumerTest() {
        consumer.channel = channel;
        consumer.handler = handler;
        consumer.dispatcher = dispatcher;
    }

    @Test
    void applies_the_original_routing_key_from_the_header_not_the_queue_name_of_the_envelope()
            throws Exception {
        consumer.consume(ringReturn);

        verify(handler, times(1)).handle(MessagingTopology.PROCESSED_KEY, BODY);
    }

    @Test
    void leaves_a_malformed_result_for_the_dispatcher_to_dead_letter_without_acking_it_twice()
            throws Exception {
        doThrow(new MalformedResultException("corpo ilegivel", new RuntimeException("eof")))
                .when(handler).handle(anyString(), any());

        consumer.consume(ringReturn);

        verify(dispatcher).deadLetter(channel, ringReturn);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(dispatcher, never()).retryOrDeadLetter(any(), any());
    }

    @Test
    void leaves_a_result_it_could_not_apply_for_the_dispatcher_to_republish_without_acking_it_twice()
            throws Exception {
        doThrow(new IllegalStateException("banco fora do ar"))
                .when(handler).handle(anyString(), any());

        consumer.consume(ringReturn);

        verify(dispatcher).retryOrDeadLetter(channel, ringReturn);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(dispatcher, never()).deadLetter(any(), any());
    }

    @Test
    void acks_a_result_that_was_applied() throws Exception {
        consumer.consume(ringReturn);

        verify(channel).basicAck(DELIVERY_TAG, false);
        verify(dispatcher, never()).deadLetter(any(), any());
        verify(dispatcher, never()).retryOrDeadLetter(any(), any());
    }

    @Test
    void a_broker_failure_while_acking_is_not_mistaken_for_a_failure_to_apply() throws Exception {
        doThrow(new IOException("broker caiu no ack"))
                .when(channel).basicAck(anyLong(), anyBoolean());

        assertThrows(IOException.class, () -> consumer.consume(ringReturn));

        verify(dispatcher, never()).retryOrDeadLetter(any(), any());
        verify(dispatcher, never()).deadLetter(any(), any());
    }
}
