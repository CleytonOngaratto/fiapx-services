package br.com.fiap.fiapx.video.domain.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VideoStatusTest {

    @Test
    void only_completed_and_failed_are_terminal() {
        assertTrue(VideoStatus.COMPLETED.terminal());
        assertTrue(VideoStatus.FAILED.terminal());
        assertFalse(VideoStatus.AWAITING_UPLOAD.terminal());
        assertFalse(VideoStatus.RECEIVED.terminal());
        assertFalse(VideoStatus.QUEUED.terminal());
        assertFalse(VideoStatus.PROCESSING.terminal());
    }

    @Test
    void the_queue_is_the_only_way_out_of_received() {
        assertTrue(VideoStatus.RECEIVED.canTransitionTo(VideoStatus.QUEUED));
        assertFalse(VideoStatus.RECEIVED.canTransitionTo(VideoStatus.COMPLETED));
        assertFalse(VideoStatus.RECEIVED.canTransitionTo(VideoStatus.FAILED));
    }

    @Test
    void a_queued_video_can_conclude_with_or_without_passing_through_processing() {
        assertTrue(VideoStatus.QUEUED.canTransitionTo(VideoStatus.PROCESSING));
        assertTrue(VideoStatus.QUEUED.canTransitionTo(VideoStatus.COMPLETED));
        assertTrue(VideoStatus.QUEUED.canTransitionTo(VideoStatus.FAILED));
        assertFalse(VideoStatus.QUEUED.canTransitionTo(VideoStatus.RECEIVED));
    }

    @Test
    void processing_concludes_but_does_not_go_back() {
        assertTrue(VideoStatus.PROCESSING.canTransitionTo(VideoStatus.COMPLETED));
        assertTrue(VideoStatus.PROCESSING.canTransitionTo(VideoStatus.FAILED));
        assertFalse(VideoStatus.PROCESSING.canTransitionTo(VideoStatus.QUEUED));
    }
}
