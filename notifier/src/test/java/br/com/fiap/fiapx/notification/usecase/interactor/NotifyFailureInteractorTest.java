package br.com.fiap.fiapx.notification.usecase.interactor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.fiap.fiapx.notification.domain.entity.FailureNotice;
import br.com.fiap.fiapx.notification.usecase.port.out.MailSenderPort;
import br.com.fiap.fiapx.notification.usecase.port.out.RecipientDirectoryPort;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotifyFailureInteractorTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");
    private static final String VIDEO_ID = "7f1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9";

    private final MailSenderPort mail = mock(MailSenderPort.class);
    private final RecipientDirectoryPort recipients = mock(RecipientDirectoryPort.class);
    private final NotifyFailureInteractor interactor = new NotifyFailureInteractor(mail, recipients);

    @Test
    void writes_the_mail_to_the_owner_with_the_reason_in_plain_words() {
        when(recipients.emailOf("rm368677")).thenReturn("rm368677@fiapx.local");

        interactor.notifyFailure(new FailureNotice(
                VIDEO_ID, "rm368677", null, "NOT_A_VIDEO", "nenhum stream de video", 3, NOW));

        MailSenderPort.Message sent = captureMail();
        assertEquals("rm368677@fiapx.local", sent.to());
        assertEquals("FIAP X: falha no processamento do video " + VIDEO_ID, sent.subject());
        assertTrue(sent.body().contains("trilha de video"));
        assertTrue(sent.body().contains("NOT_A_VIDEO"));
        assertTrue(sent.body().contains("nenhum stream de video"));
        assertTrue(sent.body().contains(VIDEO_ID));
        assertTrue(sent.body().contains("Tentativas: 3"));
        assertTrue(sent.body().contains(NOW.toString()));
    }

    @Test
    void an_unknown_code_still_produces_a_readable_mail() {
        when(recipients.emailOf("rm1")).thenReturn("rm1@fiapx.local");

        interactor.notifyFailure(new FailureNotice(VIDEO_ID, "rm1", null, "SEI_LA", null, 1, null));

        MailSenderPort.Message sent = captureMail();
        assertTrue(sent.body().contains("erro inesperado"));
        assertTrue(sent.body().contains("nao informado"));
    }

    @Test
    void a_notice_without_an_error_code_names_it_as_unknown() {
        when(recipients.emailOf("rm1")).thenReturn("rm1@fiapx.local");

        interactor.notifyFailure(new FailureNotice(VIDEO_ID, "rm1", null, null, "estourou", 2, NOW));

        assertTrue(captureMail().body().contains("Codigo do erro: desconhecido"));
    }

    @Test
    void prefers_the_address_that_travelled_in_the_event() {
        interactor.notifyFailure(new FailureNotice(
                VIDEO_ID, "rm368677", "cadastrado@gmail.com", "NOT_A_VIDEO", "sem video", 1, NOW));

        assertEquals("cadastrado@gmail.com", captureMail().to());
        verifyNoInteractions(recipients);
    }

    // A fila do broker e persistida: mensagem publicada antes do claim do JWT chega sem o campo,
    // e deixar de notificar por isso seria perder o RF5 em vez de degradar o endereco.
    @Test
    void falls_back_to_the_derived_address_when_the_event_carries_a_blank_one() {
        when(recipients.emailOf("rm368677")).thenReturn("rm368677@fiapx.local");

        interactor.notifyFailure(new FailureNotice(
                VIDEO_ID, "rm368677", "   ", "NOT_A_VIDEO", "sem video", 1, NOW));

        assertEquals("rm368677@fiapx.local", captureMail().to());
    }

    private MailSenderPort.Message captureMail() {
        ArgumentCaptor<MailSenderPort.Message> captor =
                ArgumentCaptor.forClass(MailSenderPort.Message.class);
        verify(mail).send(captor.capture());
        return captor.getValue();
    }
}
