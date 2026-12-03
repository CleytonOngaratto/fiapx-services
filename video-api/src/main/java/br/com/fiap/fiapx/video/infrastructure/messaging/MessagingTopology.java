package br.com.fiap.fiapx.video.infrastructure.messaging;

import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;

public final class MessagingTopology {

    public static final String WORK_EXCHANGE = "fiapx.videos";
    public static final String RETRY_EXCHANGE = "fiapx.videos.retry";
    public static final String DEAD_LETTER_EXCHANGE = "fiapx.videos.dlx";

    public static final String SUBMITTED_QUEUE = "video.submitted";
    public static final String RETRY_QUEUE = "video.submitted.retry";
    public static final String DEAD_LETTER_QUEUE = "video.submitted.dlq";
    public static final String RESULTS_QUEUE = "video.results";

    public static final String SUBMITTED_KEY = "video.submitted";
    public static final String PROCESSED_KEY = "video.processed";
    public static final String FAILED_KEY = "video.failed";

    private MessagingTopology() {}

    // A API declara TAMBEM a familia do video.submitted, que e consumida pelo worker: sem
    // isso, uma submissao feita antes do primeiro boot do worker sai do exchange e nao
    // chega a fila nenhuma, sem erro. O preco e que `fiapx.rabbitmq.retry-delay` tem de ser
    // o MESMO valor nos dois servicos — x-message-ttl divergente faz o queueDeclare falhar
    // com 406 PRECONDITION_FAILED e fecha o canal.
    public static void declare(Channel channel, Duration retryDelay) throws IOException {
        channel.exchangeDeclare(WORK_EXCHANGE, BuiltinExchangeType.DIRECT, true);
        channel.exchangeDeclare(RETRY_EXCHANGE, BuiltinExchangeType.DIRECT, true);
        channel.exchangeDeclare(DEAD_LETTER_EXCHANGE, BuiltinExchangeType.DIRECT, true);

        channel.queueDeclare(SUBMITTED_QUEUE, true, false, false,
                Map.of("x-dead-letter-exchange", RETRY_EXCHANGE));
        channel.queueBind(SUBMITTED_QUEUE, WORK_EXCHANGE, SUBMITTED_KEY);

        channel.queueDeclare(RETRY_QUEUE, true, false, false, Map.of(
                "x-dead-letter-exchange", WORK_EXCHANGE,
                "x-message-ttl", retryDelay.toMillis()));
        channel.queueBind(RETRY_QUEUE, RETRY_EXCHANGE, SUBMITTED_KEY);

        channel.queueDeclare(DEAD_LETTER_QUEUE, true, false, false, null);
        channel.queueBind(DEAD_LETTER_QUEUE, DEAD_LETTER_EXCHANGE, SUBMITTED_KEY);

        channel.queueDeclare(RESULTS_QUEUE, true, false, false, null);
        channel.queueBind(RESULTS_QUEUE, WORK_EXCHANGE, PROCESSED_KEY);
        channel.queueBind(RESULTS_QUEUE, WORK_EXCHANGE, FAILED_KEY);
    }
}
