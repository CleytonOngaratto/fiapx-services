package br.com.fiap.fiapx.video.usecase.port.out;

import java.util.UUID;

public interface OutboxPort {

    void enqueue(UUID aggregateId, String routingKey, String payload);
}
