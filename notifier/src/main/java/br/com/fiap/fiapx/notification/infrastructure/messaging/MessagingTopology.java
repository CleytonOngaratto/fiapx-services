package br.com.fiap.fiapx.notification.infrastructure.messaging;

import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import java.io.IOException;

public final class MessagingTopology {

    public static final String WORK_EXCHANGE = "fiapx.videos";
    public static final String FAILED_KEY = "video.failed";
    public static final String NOTIFICATIONS_QUEUE = "video.failed.notifications";

    private MessagingTopology() {}

    // Fila PROPRIA ligada a mesma routing key que a do video-api: num exchange direct, as duas
    // recebem cada video.failed. E o que faz o fan-out existir de verdade — e o motivo de o
    // notifier nao declarar a familia do video.submitted, que nao e dele.
    public static void declare(Channel channel) throws IOException {
        channel.exchangeDeclare(WORK_EXCHANGE, BuiltinExchangeType.DIRECT, true);
        channel.queueDeclare(NOTIFICATIONS_QUEUE, true, false, false, null);
        channel.queueBind(NOTIFICATIONS_QUEUE, WORK_EXCHANGE, FAILED_KEY);
    }
}
