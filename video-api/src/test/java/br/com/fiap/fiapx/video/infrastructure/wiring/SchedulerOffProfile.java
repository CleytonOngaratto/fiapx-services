package br.com.fiap.fiapx.video.infrastructure.wiring;

import io.quarkus.test.junit.QuarkusTestProfile;
import java.util.Map;

// Com o scheduler ligado o relay drena a cada 200 ms e o estado PENDING que o portao precisa
// observar desaparece antes da assercao. Desligado, quem chama drain() e o teste.
public class SchedulerOffProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("quarkus.scheduler.enabled", "false");
    }
}
