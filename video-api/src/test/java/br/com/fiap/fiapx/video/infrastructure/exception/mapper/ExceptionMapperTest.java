package br.com.fiap.fiapx.video.infrastructure.exception.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.fiap.fiapx.video.domain.entity.IllegalStateTransitionException;
import br.com.fiap.fiapx.video.domain.entity.VideoAccessDeniedException;
import br.com.fiap.fiapx.video.domain.entity.VideoNotFoundException;
import br.com.fiap.fiapx.video.domain.entity.VideoStatus;
import br.com.fiap.fiapx.video.domain.entity.ZipNotAvailableException;
import br.com.fiap.fiapx.video.domain.entity.ZipNotReadyException;
import jakarta.ws.rs.core.Response;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ExceptionMapperTest {

    private static final UUID ID = UUID.fromString("7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9");

    @Test
    void an_unknown_video_is_404() {
        assertMapped(new VideoNotFoundExceptionMapper().toResponse(new VideoNotFoundException(ID)),
                404, "not_found");
    }

    @Test
    void a_video_of_another_owner_is_403() {
        assertMapped(
                new VideoAccessDeniedExceptionMapper().toResponse(new VideoAccessDeniedException(ID)),
                403, "forbidden");
    }

    @Test
    void an_impossible_transition_is_409() {
        assertMapped(new IllegalStateTransitionExceptionMapper().toResponse(
                        new IllegalStateTransitionException(ID, VideoStatus.COMPLETED, VideoStatus.QUEUED)),
                409, "illegal_state");
    }

    @Test
    void a_video_without_a_zip_yet_is_409() {
        assertMapped(new ZipNotReadyExceptionMapper().toResponse(
                        new ZipNotReadyException(ID, VideoStatus.QUEUED)),
                409, "zip_not_ready");
    }

    @Test
    void a_zip_already_deleted_is_410() {
        assertMapped(
                new ZipNotAvailableExceptionMapper().toResponse(new ZipNotAvailableException(ID)),
                410, "zip_gone");
    }

    @SuppressWarnings("unchecked")
    private void assertMapped(Response response, int status, String code) {
        assertEquals(status, response.getStatus());
        Map<String, String> body = (Map<String, String>) response.getEntity();
        assertEquals(code, body.get("error"));
        assertEquals(true, body.get("message").contains(ID.toString()));
    }
}
