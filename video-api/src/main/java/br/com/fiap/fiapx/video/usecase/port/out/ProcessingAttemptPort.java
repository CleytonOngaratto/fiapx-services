package br.com.fiap.fiapx.video.usecase.port.out;

import java.util.UUID;

public interface ProcessingAttemptPort {

    void record(Attempt attempt);

    record Attempt(UUID videoId, String messageId, Event event, String errorCode) {

        public static Attempt started(UUID videoId, String messageId) {
            return new Attempt(videoId, messageId, Event.STARTED, null);
        }

        public static Attempt failed(UUID videoId, String messageId, String errorCode) {
            return new Attempt(videoId, messageId, Event.FAILED, errorCode);
        }
    }

    enum Event {
        STARTED,
        FAILED
    }
}
