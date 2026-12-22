package br.com.fiap.fiapx.notification.infrastructure.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

public class VideoFailedDispatcher {

    static final String ATTEMPTS_HEADER = "x-fiapx-attempts";

    private final int maxAttempts;
    private final Duration confirmTimeout;

    public VideoFailedDispatcher(int maxAttempts, Duration confirmTimeout) {
        this.maxAttempts = maxAttempts;
        this.confirmTimeout = confirmTimeout;
    }

    // Contador em header proprio: o x-death so ganha entrada "rejected" onde houve basicReject, e
    // nesta rede a volta e por TTL de republicacao explicita, que produz "expired" - um contador
    // lido do x-death ficaria preso em zero e o anel nunca terminaria.
    static long attempts(Delivery delivery) {
        return headersOf(delivery).get(ATTEMPTS_HEADER) instanceof Number count
                ? count.longValue()
                : 0;
    }

    public void retryOrDeadLetter(Channel channel, Delivery delivery) throws IOException {
        long attempt = attempts(delivery) + 1;
        String queue = attempt >= maxAttempts
                ? MessagingTopology.NOTIFICATIONS_DEAD_LETTER_QUEUE
                : MessagingTopology.NOTIFICATIONS_RETRY_QUEUE;
        publishAndAck(channel, delivery, queue, attempt);
    }

    // Corpo ilegivel nao melhora numa segunda leitura: mandar ao anel adiaria a mesma perda por
    // maxAttempts voltas, e ackar em silencio deixaria a DLQ vazia por PERDA. A DLQ e o unico
    // destino que preserva o aviso de falha para inspecao.
    public void deadLetter(Channel channel, Delivery delivery) throws IOException {
        publishAndAck(channel, delivery, MessagingTopology.NOTIFICATIONS_DEAD_LETTER_QUEUE,
                attempts(delivery) + 1);
    }

    private void publishAndAck(Channel channel, Delivery delivery, String queue, long attempt)
            throws IOException {
        channel.basicPublish(MessagingTopology.DEFAULT_EXCHANGE, queue,
                propertiesWith(delivery, attempt), delivery.getBody());
        ackAfterConfirms(channel, delivery.getEnvelope().getDeliveryTag());
    }

    // Ack antes do confirm perderia o aviso de falha sem sinal nenhum: a entrega sai da fila e a
    // republicacao que ninguem confirmou pode nunca ter existido.
    private void ackAfterConfirms(Channel channel, long deliveryTag) throws IOException {
        try {
            channel.waitForConfirmsOrDie(confirmTimeout.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("espera do confirm interrompida", e);
        } catch (TimeoutException e) {
            throw new IllegalStateException("broker nao confirmou dentro de " + confirmTimeout, e);
        }
        channel.basicAck(deliveryTag, false);
    }

    private AMQP.BasicProperties propertiesWith(Delivery delivery, long attempt) {
        AMQP.BasicProperties source = delivery.getProperties();
        Map<String, Object> headers = new HashMap<>(headersOf(delivery));
        headers.put(ATTEMPTS_HEADER, attempt);
        AMQP.BasicProperties.Builder builder =
                source == null ? new AMQP.BasicProperties.Builder() : source.builder();
        return builder.headers(headers).contentType("application/json").deliveryMode(2).build();
    }

    private static Map<String, Object> headersOf(Delivery delivery) {
        AMQP.BasicProperties properties = delivery.getProperties();
        if (properties == null || properties.getHeaders() == null) {
            return Map.of();
        }
        return properties.getHeaders();
    }
}
