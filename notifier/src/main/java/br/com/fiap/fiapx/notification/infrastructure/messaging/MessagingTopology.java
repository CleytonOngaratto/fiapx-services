package br.com.fiap.fiapx.notification.infrastructure.messaging;

import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;

public final class MessagingTopology {

    public static final String WORK_EXCHANGE = "fiapx.videos";
    public static final String DEFAULT_EXCHANGE = "";
    public static final String FAILED_KEY = "video.failed";
    public static final String NOTIFICATIONS_QUEUE = "video.failed.notifications";
    public static final String NOTIFICATIONS_RETRY_QUEUE = "video.failed.notifications.retry";
    public static final String NOTIFICATIONS_DEAD_LETTER_QUEUE = "video.failed.notifications.dlq";

    private MessagingTopology() {}

    // Fila PROPRIA ligada a mesma routing key que a do video-api: num exchange direct, as duas
    // recebem cada video.failed. E o que faz o fan-out existir de verdade — e o motivo de o
    // notifier nao declarar a familia do video.submitted, que nao e dele.
    public static void declare(Channel channel, Duration retryDelay) throws IOException {
        channel.exchangeDeclare(WORK_EXCHANGE, BuiltinExchangeType.DIRECT, true);
        channel.queueDeclare(NOTIFICATIONS_QUEUE, true, false, false, null);
        channel.queueBind(NOTIFICATIONS_QUEUE, WORK_EXCHANGE, FAILED_KEY);

        // Os argumentos da NOTIFICATIONS_QUEUE acima ficam NULOS de proposito: o PVC do broker e
        // persistido, entao redeclara-la com x-dead-letter-exchange daria 406 PRECONDITION_FAILED.
        //
        // E a volta do anel NAO passa pelo WORK_EXCHANGE, pelo mesmo motivo que no video-api, so
        // que no sentido inverso: a video.results da API esta amarrada a esta MESMA chave
        // video.failed, entao republicar ali faria a API reaplicar a falha a cada volta. O
        // exchange default entrega direto na fila cujo nome e a routing key.
        channel.queueDeclare(NOTIFICATIONS_RETRY_QUEUE, true, false, false, Map.of(
                "x-dead-letter-exchange", DEFAULT_EXCHANGE,
                "x-dead-letter-routing-key", NOTIFICATIONS_QUEUE,
                "x-message-ttl", retryDelay.toMillis()));

        channel.queueDeclare(NOTIFICATIONS_DEAD_LETTER_QUEUE, true, false, false, null);
    }
}
