package br.com.fiap.fiapx.notification.infrastructure.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.Envelope;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class VideoFailedConsumerTest {

    private static final long DELIVERY_TAG = 7L;

    private final Channel channel = mock(Channel.class);
    private final VideoFailedHandler handler = mock(VideoFailedHandler.class);
    private final VideoFailedDispatcher dispatcher = mock(VideoFailedDispatcher.class);
    private final VideoFailedConsumer consumer = new VideoFailedConsumer();
    private final Delivery delivery = new Delivery(
            new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                    MessagingTopology.FAILED_KEY),
            new AMQP.BasicProperties.Builder().contentType("application/json").build(),
            "{".getBytes(StandardCharsets.UTF_8));

    VideoFailedConsumerTest() {
        consumer.channel = channel;
        consumer.handler = handler;
        consumer.dispatcher = dispatcher;
    }

    @Test
    void sends_a_malformed_notice_to_the_dead_letter_queue_instead_of_acking_it() throws Exception {
        doThrow(new MalformedFailureException("corpo ilegivel", new RuntimeException("eof")))
                .when(handler).handle(any());

        consumer.consume(delivery);

        verify(dispatcher).deadLetter(channel, delivery);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }

    @Test
    void sends_a_notice_whose_delivery_failed_back_to_the_ring() throws Exception {
        doThrow(new IllegalStateException("smtp fora do ar")).when(handler).handle(any());

        consumer.consume(delivery);

        verify(dispatcher).retryOrDeadLetter(channel, delivery);
        verify(dispatcher, never()).deadLetter(any(), any());
    }

    @Test
    void acks_a_notice_that_was_delivered() throws Exception {
        consumer.consume(delivery);

        verify(channel).basicAck(DELIVERY_TAG, false);
        verify(dispatcher, never()).deadLetter(any(), any());
        verify(dispatcher, never()).retryOrDeadLetter(any(), any());
    }
}
