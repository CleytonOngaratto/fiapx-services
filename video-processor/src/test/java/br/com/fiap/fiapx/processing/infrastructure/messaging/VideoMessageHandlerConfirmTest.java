package br.com.fiap.fiapx.processing.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingException;
import br.com.fiap.fiapx.processing.usecase.port.in.ProcessVideoUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.Envelope;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class VideoMessageHandlerConfirmTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final long DELIVERY_TAG = 7L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Channel channel = mock(Channel.class);
    private final ProcessVideoUseCase succeeds = command ->
            new ProcessVideoUseCase.Result("zips/rm368677/v1/frames.zip", 25, 10_485_760L, null, false);

    @Test
    void waits_for_the_broker_confirm_before_acking_a_processed_video() throws Exception {
        handler(succeeds).handle(channel, delivery());

        InOrder order = inOrder(channel);
        order.verify(channel).basicPublish(anyString(), eq(MessagingTopology.PROCESSED_KEY),
                any(AMQP.BasicProperties.class), any(byte[].class));
        order.verify(channel).waitForConfirmsOrDie(CONFIRM_TIMEOUT.toMillis());
        order.verify(channel).basicAck(DELIVERY_TAG, false);
    }

    @Test
    void returns_the_delivery_to_the_ring_when_the_broker_nacks_the_result() throws Exception {
        doThrow(new IOException("nack")).when(channel).waitForConfirmsOrDie(anyLong());

        handler(succeeds).handle(channel, delivery());

        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(channel).basicReject(DELIVERY_TAG, false);
    }

    @Test
    void returns_the_delivery_to_the_ring_when_the_confirm_does_not_arrive_in_time() throws Exception {
        doThrow(new TimeoutException()).when(channel).waitForConfirmsOrDie(anyLong());

        handler(succeeds).handle(channel, delivery());

        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(channel).basicReject(DELIVERY_TAG, false);
    }

    @Test
    void refuses_to_ack_a_permanent_failure_the_broker_never_confirmed() throws Exception {
        doThrow(new TimeoutException()).when(channel).waitForConfirmsOrDie(anyLong());
        ProcessVideoUseCase notAVideo = command -> {
            throw new ProcessingException(ProcessingErrorCode.NOT_A_VIDEO, "sem stream de video");
        };

        assertThrows(IllegalStateException.class,
                () -> handler(notAVideo).handle(channel, delivery()));

        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }

    @Test
    void rejects_without_waiting_for_any_confirm_when_nothing_was_published() throws Exception {
        ProcessVideoUseCase downloadFailed = command -> {
            throw new ProcessingException(ProcessingErrorCode.DOWNLOAD_FAILED, "s3 fora do ar");
        };

        handler(downloadFailed).handle(channel, delivery());

        verify(channel).basicReject(DELIVERY_TAG, false);
        verify(channel, never()).waitForConfirmsOrDie(anyLong());
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }

    private static VideoMessageHandler handler(ProcessVideoUseCase useCase) {
        return new VideoMessageHandler(useCase, MAPPER, MAX_ATTEMPTS, CONFIRM_TIMEOUT);
    }

    private static Delivery delivery() throws IOException {
        VideoSubmittedMessage message = new VideoSubmittedMessage(
                "m-1", "v1", "rm368677", "videos/rm368677/v1/source.mp4",
                "aluno@fiapx.local", Instant.now().toString());
        return new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                        MessagingTopology.SUBMITTED_KEY),
                new AMQP.BasicProperties.Builder().build(),
                MAPPER.writeValueAsString(message).getBytes(StandardCharsets.UTF_8));
    }
}
