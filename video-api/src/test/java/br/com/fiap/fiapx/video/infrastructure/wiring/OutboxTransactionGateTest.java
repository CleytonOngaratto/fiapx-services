package br.com.fiap.fiapx.video.infrastructure.wiring;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.shared.infrastructure.wiring.PlatformResource;
import br.com.fiap.fiapx.shared.infrastructure.wiring.TestTokens;
import br.com.fiap.fiapx.video.infrastructure.messaging.EventPublisher;
import br.com.fiap.fiapx.video.infrastructure.messaging.MessagingTopology;
import br.com.fiap.fiapx.video.infrastructure.messaging.OutboxRelay;
import br.com.fiap.fiapx.video.infrastructure.persistence.OutboxStatus;
import br.com.fiap.fiapx.video.usecase.port.out.ObjectStoragePort;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestProfile(SchedulerOffProfile.class)
@QuarkusTestResource(PlatformResource.class)
class OutboxTransactionGateTest {

    private static final String OWNER = "rm368677";

    @InjectMock
    ObjectStoragePort storage;

    @InjectSpy
    EventPublisher publisher;

    @Inject
    OutboxRelay relay;

    @Inject
    TransactionProbe probe;

    @Inject
    Connection connection;

    @BeforeEach
    void storageAlwaysAnswers() {
        when(storage.presignUpload(any(), any()))
                .thenReturn(new ObjectStoragePort.PresignedUpload("http://localhost:9090/signed", 900));
        when(storage.sourceExists(any())).thenReturn(true);
    }

    @Test
    void a_rollback_leaves_neither_the_transition_nor_the_event() {
        UUID videoId = requestUpload();

        assertThrows(TransactionProbe.DeliberateFailure.class,
                () -> probe.completeThenFail(videoId, OWNER));

        assertEquals("AWAITING_UPLOAD", statusOf(videoId),
                "a transicao sobreviveu ao rollback");
        assertEquals(List.of(), probe.outboxRowsFor(videoId),
                "o evento sobreviveu ao rollback: transicao e evento nao sao atomicos");
    }

    @Test
    void a_failed_publish_keeps_the_row_pending_and_the_retry_publishes_exactly_once()
            throws Exception {
        UUID videoId = requestUpload();
        complete(videoId);

        assertEquals(List.of(new TransactionProbe.OutboxRow(OutboxStatus.PENDING, 0)),
                probe.outboxRowsFor(videoId));

        try (Channel channel = connection.createChannel()) {
            emptyTheQueue(channel);

            doThrow(new UncheckedIOException(new IOException("broker fora")))
                    .doCallRealMethod().when(publisher).publish(any(), any());

            assertThrows(UncheckedIOException.class, relay::drain);

            assertEquals(List.of(new TransactionProbe.OutboxRow(OutboxStatus.PENDING, 0)),
                    probe.outboxRowsFor(videoId),
                    "o publish falhou e a linha mudou de estado");
            assertEquals(0, submittedCountFor(channel, videoId),
                    "o publish falhou e algo chegou ao broker");

            relay.drain();

            assertEquals(List.of(new TransactionProbe.OutboxRow(OutboxStatus.SENT, 1)),
                    probe.outboxRowsFor(videoId));
            assertEquals(1, submittedCountFor(channel, videoId),
                    "o retry nao publicou exatamente uma vez");
        }
    }

    private UUID requestUpload() {
        return UUID.fromString(given().contentType(ContentType.JSON)
                .auth().oauth2(TestTokens.bearerFor(OWNER))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().path("videoId"));
    }

    private void complete(UUID videoId) {
        given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().post("/videos/%s/complete".formatted(videoId))
                .then().statusCode(202);
    }

    private String statusOf(UUID videoId) {
        return given().auth().oauth2(TestTokens.bearerFor(OWNER))
                .when().get("/videos")
                .then().statusCode(200)
                .extract().jsonPath()
                .getString("find { it.videoId == '%s' }.status".formatted(videoId));
    }

    // O relay drena toda a tabela, e outras classes de teste deixam linhas na mesma base. Por
    // isso a contagem e por videoId, e nao "quantas mensagens ha na fila".
    private int submittedCountFor(Channel channel, UUID videoId) throws IOException {
        int found = 0;
        GetResponse response;
        while ((response = channel.basicGet(MessagingTopology.SUBMITTED_QUEUE, true)) != null) {
            if (new String(response.getBody(), StandardCharsets.UTF_8).contains(videoId.toString())) {
                found++;
            }
        }
        return found;
    }

    private void emptyTheQueue(Channel channel) throws IOException {
        while (channel.basicGet(MessagingTopology.SUBMITTED_QUEUE, true) != null) {
            continue;
        }
    }
}
