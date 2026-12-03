package br.com.fiap.fiapx.video.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JacksonEventSerializerTest {

    private final JacksonEventSerializer serializer = new JacksonEventSerializer(new ObjectMapper());

    @Test
    void serializes_the_event_payload() {
        assertEquals("{\"videoId\":\"abc\"}", serializer.toJson(Map.of("videoId", "abc")));
    }

    @Test
    void turns_an_unserializable_event_into_a_loud_failure() {
        assertThrows(IllegalStateException.class, () -> serializer.toJson(new Object()));
    }
}
