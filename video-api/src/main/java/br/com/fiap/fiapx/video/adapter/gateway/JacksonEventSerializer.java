package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.usecase.port.out.EventSerializerPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class JacksonEventSerializer implements EventSerializerPort {

    private final ObjectMapper objectMapper;

    public JacksonEventSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String toJson(Object event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("evento nao serializavel: " + event.getClass(), e);
        }
    }
}
