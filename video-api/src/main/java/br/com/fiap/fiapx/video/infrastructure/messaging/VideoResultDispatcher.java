package br.com.fiap.fiapx.video.infrastructure.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

public class VideoResultDispatcher {

    static final String ATTEMPTS_HEADER = "x-fiapx-attempts";
    static final String ROUTING_KEY_HEADER = "x-fiapx-routing-key";

    private final int maxAttempts;
    private final Duration confirmTimeout;

    public VideoResultDispatcher(int maxAttempts, Duration confirmTimeout) {
        this.maxAttempts = maxAttempts;
        this.confirmTimeout = confirmTimeout;
    }

    // Na volta do anel a chave do envelope e o nome da fila, e nao video.processed ou
    // video.failed: sem este header o switch do VideoResultHandler cairia no default e
    // descartaria o resultado como malformado.
    public static String routingKey(Delivery delivery) {
        String original = text(headersOf(delivery).get(ROUTING_KEY_HEADER));
        return original == null ? delivery.getEnvelope().getRoutingKey() : original;
    }

    // O x-death nao serve de contador nesta rede: a entrada "rejected" so existe onde houve
    // basicReject, e aqui a republicacao e explicita — a volta do TTL produz "expired".
    static long attempts(Delivery delivery) {
        return headersOf(delivery).get(ATTEMPTS_HEADER) instanceof Number count
                ? count.longValue()
                : 0;
    }

    public void retryOrDeadLetter(Channel channel, Delivery delivery) throws IOException {
        long attempt = attempts(delivery) + 1;
        String queue = attempt >= maxAttempts
                ? MessagingTopology.RESULTS_DEAD_LETTER_QUEUE
                : MessagingTopology.RESULTS_RETRY_QUEUE;
        publishAndAck(channel, delivery, queue, attempt);
    }

    // Corpo ilegivel nao melhora numa segunda leitura: mandar ao anel adiaria a mesma perda por
    // maxAttempts voltas, e ackar em silencio deixaria a DLQ vazia por PERDA. A DLQ e o unico
    // destino que preserva a mensagem para inspecao.
    public void deadLetter(Channel channel, Delivery delivery) throws IOException {
        publishAndAck(channel, delivery, MessagingTopology.RESULTS_DEAD_LETTER_QUEUE,
                attempts(delivery) + 1);
    }

    private void publishAndAck(Channel channel, Delivery delivery, String queue, long attempt)
            throws IOException {
        channel.basicPublish(MessagingTopology.DEFAULT_EXCHANGE, queue,
                propertiesWith(delivery, attempt), delivery.getBody());
        ackAfterConfirms(channel, delivery.getEnvelope().getDeliveryTag());
    }

    // Ack antes do confirm perderia o resultado sem sinal nenhum: a entrega sai da fila e a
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
        headers.putIfAbsent(ROUTING_KEY_HEADER, delivery.getEnvelope().getRoutingKey());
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

    // O broker devolve header de texto como LongString, nao como String.
    private static String text(Object value) {
        return value == null ? null : value.toString();
    }
}
