package br.com.fiap.fiapx.notification.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class FailureNoticeTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    @Test
    void keeps_what_the_event_carried() {
        FailureNotice notice = new FailureNotice(
                "7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9", "rm368677", "aluno@fiapx.local",
                "NOT_A_VIDEO", "sem video", 3, NOW);

        assertEquals("rm368677", notice.ownerId());
        assertEquals("aluno@fiapx.local", notice.recipientEmail());
        assertEquals("NOT_A_VIDEO", notice.errorCode());
        assertEquals(3, notice.attempts());
        assertEquals(NOW, notice.failedAt());
    }

    @Test
    void refuses_an_event_without_the_video() {
        assertThrows(IllegalArgumentException.class,
                () -> new FailureNotice(null, "rm368677", null, "X", "y", 1, NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new FailureNotice("  ", "rm368677", null, "X", "y", 1, NOW));
    }

    @Test
    void refuses_an_event_without_the_owner() {
        assertThrows(IllegalArgumentException.class,
                () -> new FailureNotice("video-1", null, null, "X", "y", 1, NOW));
        assertThrows(IllegalArgumentException.class,
                () -> new FailureNotice("video-1", "", null, "X", "y", 1, NOW));
    }

    @Test
    void refuses_a_negative_attempt_count() {
        assertThrows(IllegalArgumentException.class,
                () -> new FailureNotice("video-1", "rm368677", null, "X", "y", -1, NOW));
    }

    @Test
    void knows_when_the_ring_gave_up() {
        assertTrue(new FailureNotice("v", "rm1", null, "X", "y", 3, NOW).exhausted(3));
        assertFalse(new FailureNotice("v", "rm1", null, "X", "y", 1, NOW).exhausted(3));
    }
}
