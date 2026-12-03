package br.com.fiap.fiapx.notification.adapter.gateway;

import br.com.fiap.fiapx.notification.usecase.port.out.MailSenderPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class MailerSenderGateway implements MailSenderPort {

    private final Mailer mailer;
    private final Counter sent;

    public MailerSenderGateway(Mailer mailer, MeterRegistry registry) {
        this.mailer = mailer;
        this.sent = Counter.builder("fiapx.notifications.sent")
                .description("e-mails de falha entregues ao servidor SMTP")
                .register(registry);
    }

    @Override
    public void send(MailSenderPort.Message message) {
        mailer.send(Mail.withText(message.to(), message.subject(), message.body()));
        sent.increment();
    }
}
