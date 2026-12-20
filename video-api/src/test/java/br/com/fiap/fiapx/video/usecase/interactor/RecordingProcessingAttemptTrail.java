package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.usecase.port.out.ProcessingAttemptPort;
import java.util.ArrayList;
import java.util.List;

class RecordingProcessingAttemptTrail implements ProcessingAttemptPort {

    private final List<Attempt> recorded = new ArrayList<>();

    @Override
    public void record(Attempt attempt) {
        recorded.add(attempt);
    }

    List<Attempt> recorded() {
        return List.copyOf(recorded);
    }
}
