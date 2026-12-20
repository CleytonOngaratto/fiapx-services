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
    public static final String DEFAULT_EXCHANGE = "";

    public static final String SUBMITTED_QUEUE = "video.submitted";
    public static final String RETRY_QUEUE = "video.submitted.retry";
    public static final String DEAD_LETTER_QUEUE = "video.submitted.dlq";
    public static final String RESULTS_QUEUE = "video.results";
    public static final String RESULTS_RETRY_QUEUE = "video.results.retry";
    public static final String RESULTS_DEAD_LETTER_QUEUE = "video.results.dlq";

    public static final String SUBMITTED_KEY = "video.submitted";
    public static final String PROCESSING_KEY = "video.processing";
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
        channel.queueBind(RESULTS_QUEUE, WORK_EXCHANGE, PROCESSING_KEY);
        channel.queueBind(RESULTS_QUEUE, WORK_EXCHANGE, PROCESSED_KEY);
        channel.queueBind(RESULTS_QUEUE, WORK_EXCHANGE, FAILED_KEY);

        // Os argumentos da RESULTS_QUEUE acima ficam NULOS de proposito: o PVC do broker e
        // persistido, entao a fila sobrevive a restart e a helm upgrade, e redeclara-la com
        // x-dead-letter-exchange daria 406 PRECONDITION_FAILED fechando o canal.
        //
        // Por isso a rede e so de filas novas, e a volta do anel NAO passa pelo WORK_EXCHANGE:
        // a fila do notifier esta amarrada ao MESMO exchange e a MESMA chave video.failed, logo
        // republicar ali mandaria um segundo e-mail do RF5 a cada volta. O exchange default
        // entrega direto na fila cujo nome e a routing key, sem binding e sem tocar no notifier.
        channel.queueDeclare(RESULTS_RETRY_QUEUE, true, false, false, Map.of(
                "x-dead-letter-exchange", DEFAULT_EXCHANGE,
                "x-dead-letter-routing-key", RESULTS_QUEUE,
                "x-message-ttl", retryDelay.toMillis()));

        channel.queueDeclare(RESULTS_DEAD_LETTER_QUEUE, true, false, false, null);
    }
}
