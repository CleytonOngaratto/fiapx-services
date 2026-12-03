package br.com.fiap.fiapx.notification.infrastructure.wiring;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.fiap.fiapx.notification.infrastructure.messaging.MessagingTopology;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.mailer.Mail;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(BrokerResource.class)
class NotifierWiringTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Inject
    Connection connection;

    @Inject
    MockMailbox mailbox;

    @BeforeEach
    void emptyTheMailbox() {
        mailbox.clear();
    }

    @Test
    void readiness_reports_the_broker_connection() {
        given().when().get("/q/health/ready")
                .then().statusCode(200)
                .body("checks.name", org.hamcrest.Matchers.hasItem("rabbitmq-connection"));
    }

    @Test
    void a_failed_video_turns_into_one_mail_to_its_owner() throws Exception {
        String videoId = UUID.randomUUID().toString();

        try (Channel channel = connection.createChannel()) {
            publishFailed(channel, videoId, "rm368677", "NOT_A_VIDEO");

            List<Mail> received = awaitMail("rm368677@fiapx.local");
            assertEquals(1, received.size());
            Mail mail = received.getFirst();
            assertEquals("FIAP X: falha no processamento do video " + videoId, mail.getSubject());
            assertTrue(mail.getText().contains("trilha de video"));
            assertTrue(mail.getText().contains("Tentativas: 3"));
        }
    }

    @Test
    void an_unparseable_event_is_dropped_without_mail_and_without_blocking_the_next_one()
            throws Exception {
        try (Channel channel = connection.createChannel()) {
            channel.basicPublish(MessagingTopology.WORK_EXCHANGE, MessagingTopology.FAILED_KEY, null,
                    "nao sou json".getBytes(StandardCharsets.UTF_8));

            String videoId = UUID.randomUUID().toString();
            publishFailed(channel, videoId, "rm999999", "UPLOAD_FAILED");

            assertEquals(1, awaitMail("rm999999@fiapx.local").size());
            assertTrue(mailbox.getMailsSentTo("rm368677@fiapx.local").isEmpty());
        }
    }

    @Test
    void the_metric_of_sent_notifications_is_exposed() throws Exception {
        try (Channel channel = connection.createChannel()) {
            publishFailed(channel, UUID.randomUUID().toString(), "rm111111", "ARCHIVE_FAILED");
            awaitMail("rm111111@fiapx.local");
        }

        given().when().get("/q/metrics")
                .then().statusCode(200)
                .body(org.hamcrest.Matchers.containsString("fiapx_notifications_sent_total"));
    }

    private void publishFailed(Channel channel, String videoId, String ownerId, String errorCode)
            throws IOException {
        Map<String, Object> event = Map.of(
                "messageId", "f-" + videoId,
                "videoId", videoId,
                "ownerId", ownerId,
                "errorCode", errorCode,
                "errorMessage", "detalhe tecnico do worker",
                "attempts", 3,
                "failedAt", Instant.now().toString());
        channel.basicPublish(MessagingTopology.WORK_EXCHANGE, MessagingTopology.FAILED_KEY, null,
                MAPPER.writeValueAsString(event).getBytes(StandardCharsets.UTF_8));
    }

    private List<Mail> awaitMail(String recipient) throws InterruptedException {
        for (int attempt = 0; attempt < 100; attempt++) {
            List<Mail> sent = mailbox.getMailsSentTo(recipient);
            if (!sent.isEmpty()) {
                return sent;
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        return mailbox.getMailsSentTo(recipient);
    }
}
