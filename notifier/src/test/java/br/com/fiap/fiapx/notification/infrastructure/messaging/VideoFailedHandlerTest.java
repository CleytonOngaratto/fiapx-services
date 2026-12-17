package br.com.fiap.fiapx.notification.infrastructure.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import br.com.fiap.fiapx.notification.domain.entity.FailureNotice;
import br.com.fiap.fiapx.notification.usecase.port.in.NotifyFailureUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class VideoFailedHandlerTest {

    private final NotifyFailureUseCase notifyFailure = mock(NotifyFailureUseCase.class);
    private final VideoFailedHandler handler = handler();

    @Test
    void turns_the_event_into_a_notice() {
        handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","ownerId":"rm368677",
                 "recipientEmail":"aluno@fiapx.local",
                 "errorCode":"NOT_A_VIDEO","errorMessage":"sem stream","attempts":3,
                 "failedAt":"2026-12-03T12:00:00Z"}"""));

        FailureNotice notice = captureNotice();
        assertEquals("video-1", notice.videoId());
        assertEquals("rm368677", notice.ownerId());
        assertEquals("aluno@fiapx.local", notice.recipientEmail());
        assertEquals(3, notice.attempts());
        assertEquals(Instant.parse("2026-12-03T12:00:00Z"), notice.failedAt());
    }

    @Test
    void an_unreadable_timestamp_does_not_cost_the_notification() {
        handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","ownerId":"rm368677",
                 "errorCode":"NOT_A_VIDEO","errorMessage":"sem stream","attempts":1,
                 "failedAt":"ontem de tarde"}"""));

        assertNull(captureNotice().failedAt());
    }

    @Test
    void a_missing_timestamp_does_not_cost_the_notification() {
        handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","ownerId":"rm368677","attempts":1}"""));

        assertNull(captureNotice().failedAt());
    }

    @Test
    void an_event_published_before_the_claim_existed_carries_no_recipient() {
        handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","ownerId":"rm368677","attempts":1}"""));

        assertNull(captureNotice().recipientEmail());
    }

    @Test
    void ignores_a_field_that_the_notifier_does_not_consume() {
        handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","ownerId":"rm368677","attempts":1,
                 "zipKey":"zips/x.zip"}"""));

        assertEquals("video-1", captureNotice().videoId());
    }

    @Test
    void refuses_a_body_that_is_not_json() {
        assertThrows(MalformedFailureException.class, () -> handler.handle(body("nao sou json")));
        verifyNoInteractions(notifyFailure);
    }

    @Test
    void refuses_an_event_without_the_owner() {
        assertThrows(MalformedFailureException.class, () -> handler.handle(body("""
                {"messageId":"f-1","videoId":"video-1","attempts":1}""")));
        verifyNoInteractions(notifyFailure);
    }

    private VideoFailedHandler handler() {
        VideoFailedHandler created = new VideoFailedHandler();
        created.notifyFailure = notifyFailure;
        created.objectMapper = new ObjectMapper();
        return created;
    }

    private FailureNotice captureNotice() {
        ArgumentCaptor<FailureNotice> captor = ArgumentCaptor.forClass(FailureNotice.class);
        verify(notifyFailure).notifyFailure(captor.capture());
        return captor.getValue();
    }

    private byte[] body(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }
}
