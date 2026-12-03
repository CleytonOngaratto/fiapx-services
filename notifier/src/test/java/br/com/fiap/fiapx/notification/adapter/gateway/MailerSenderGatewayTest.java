package br.com.fiap.fiapx.notification.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.fiap.fiapx.notification.usecase.port.out.MailSenderPort;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MailerSenderGatewayTest {

    private final Mailer mailer = mock(Mailer.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MailerSenderGateway gateway = new MailerSenderGateway(mailer, registry);

    @Test
    void hands_the_text_mail_to_the_mailer() {
        gateway.send(new MailSenderPort.Message("rm368677@fiapx.local", "assunto", "corpo"));

        ArgumentCaptor<Mail> captor = ArgumentCaptor.forClass(Mail.class);
        verify(mailer).send(captor.capture());

        Mail sent = captor.getValue();
        assertEquals("rm368677@fiapx.local", sent.getTo().getFirst());
        assertEquals("assunto", sent.getSubject());
        assertEquals("corpo", sent.getText());
    }

    @Test
    void counts_every_mail_it_sends() {
        gateway.send(new MailSenderPort.Message("a@fiapx.local", "s", "b"));
        gateway.send(new MailSenderPort.Message("b@fiapx.local", "s", "b"));

        assertEquals(2.0, registry.get("fiapx.notifications.sent").counter().count());
    }
}
