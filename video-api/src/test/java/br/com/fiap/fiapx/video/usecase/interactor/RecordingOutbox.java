package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.usecase.port.out.OutboxPort;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

class RecordingOutbox implements OutboxPort {

    record Row(UUID aggregateId, String routingKey, String payload) {}

    private final List<Row> rows = new ArrayList<>();

    @Override
    public void enqueue(UUID aggregateId, String routingKey, String payload) {
        rows.add(new Row(aggregateId, routingKey, payload));
    }

    List<Row> rows() {
        return rows;
    }
}
