package br.com.fiap.fiapx.processing.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import br.com.fiap.fiapx.processing.adapter.dto.VideoFailedMessage;
import br.com.fiap.fiapx.processing.adapter.dto.VideoSubmittedMessage;
import br.com.fiap.fiapx.processing.domain.entity.ProcessingErrorCode;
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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class VideoMessageHandlerExhaustedTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);
    private static final long DELIVERY_TAG = 11L;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Channel channel = mock(Channel.class);

    @Test
    void names_the_exhausted_ring_instead_of_blaming_the_frame_extraction() throws Exception {
        handler().handle(channel, exhaustedDelivery());

        assertEquals(ProcessingErrorCode.RETRIES_EXHAUSTED.name(), publishedFailure().errorCode());
    }

    @Test
    void reports_the_attempts_it_actually_spent() throws Exception {
        handler().handle(channel, exhaustedDelivery());

        assertEquals(MAX_ATTEMPTS, publishedFailure().attempts());
    }

    @Test
    void parks_the_body_in_the_dead_letter_exchange_and_acks_after_the_confirm() throws Exception {
        handler().handle(channel, exhaustedDelivery());

        verify(channel).basicPublish(eq(MessagingTopology.DEAD_LETTER_EXCHANGE),
                eq(MessagingTopology.SUBMITTED_KEY), any(AMQP.BasicProperties.class),
                any(byte[].class));
        verify(channel).waitForConfirmsOrDie(CONFIRM_TIMEOUT.toMillis());
        verify(channel).basicAck(DELIVERY_TAG, false);
        verify(channel, never()).basicReject(DELIVERY_TAG, false);
    }

    private VideoFailedMessage publishedFailure() throws IOException {
        ArgumentCaptor<byte[]> body = ArgumentCaptor.forClass(byte[].class);
        verify(channel).basicPublish(eq(MessagingTopology.WORK_EXCHANGE),
                eq(MessagingTopology.FAILED_KEY), any(AMQP.BasicProperties.class), body.capture());
        return MAPPER.readValue(body.getValue(), VideoFailedMessage.class);
    }

    private static VideoMessageHandler handler() {
        return new VideoMessageHandler(neverCalledUseCase(), MAPPER, MAX_ATTEMPTS, CONFIRM_TIMEOUT);
    }

    private static ProcessVideoUseCase neverCalledUseCase() {
        return command -> {
            throw new AssertionError("o caso de uso nao pode rodar com o anel esgotado");
        };
    }

    private static Delivery exhaustedDelivery() throws IOException {
        VideoSubmittedMessage message = new VideoSubmittedMessage(
                "m-1", "v1", "rm368677", "videos/rm368677/v1/source.mp4",
                "aluno@fiapx.local", Instant.now().toString());
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .headers(Map.of("x-death", List.of(Map.of(
                        "reason", "rejected",
                        "queue", MessagingTopology.SUBMITTED_QUEUE,
                        "count", (long) MAX_ATTEMPTS))))
                .build();
        return new Delivery(
                new Envelope(DELIVERY_TAG, false, MessagingTopology.WORK_EXCHANGE,
                        MessagingTopology.SUBMITTED_KEY),
                properties,
                MAPPER.writeValueAsString(message).getBytes(StandardCharsets.UTF_8));
    }
}
