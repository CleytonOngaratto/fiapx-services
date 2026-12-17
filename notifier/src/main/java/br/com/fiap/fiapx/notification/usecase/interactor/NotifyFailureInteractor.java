package br.com.fiap.fiapx.notification.usecase.interactor;

import br.com.fiap.fiapx.notification.domain.entity.FailureNotice;
import br.com.fiap.fiapx.notification.domain.entity.FailureReason;
import br.com.fiap.fiapx.notification.usecase.port.in.NotifyFailureUseCase;
import br.com.fiap.fiapx.notification.usecase.port.out.MailSenderPort;
import br.com.fiap.fiapx.notification.usecase.port.out.RecipientDirectoryPort;

public class NotifyFailureInteractor implements NotifyFailureUseCase {

    private final MailSenderPort mail;
    private final RecipientDirectoryPort recipients;

    public NotifyFailureInteractor(MailSenderPort mail, RecipientDirectoryPort recipients) {
        this.mail = mail;
        this.recipients = recipients;
    }

    @Override
    public void notifyFailure(FailureNotice notice) {
        mail.send(new MailSenderPort.Message(
                recipientOf(notice),
                "FIAP X: falha no processamento do video " + notice.videoId(),
                body(notice)));
    }

    // O e-mail chega no proprio evento desde que o claim do JWT existe, mas a fila do broker
    // e persistida: uma mensagem publicada antes disso ainda chega sem o campo, e perder a
    // notificacao do RF5 por isso seria pior do que mandar para o endereco derivado.
    private String recipientOf(FailureNotice notice) {
        String declared = notice.recipientEmail();
        if (declared == null || declared.isBlank()) {
            return recipients.emailOf(notice.ownerId());
        }
        return declared;
    }

    private String body(FailureNotice notice) {
        return """
                %s

                Video: %s
                Codigo do erro: %s
                Detalhe tecnico: %s
                Tentativas: %d
                Horario da falha: %s

                Envie o arquivo novamente pelo portal. Se o erro repetir, procure o suporte.
                """.formatted(
                FailureReason.describe(notice.errorCode()),
                notice.videoId(),
                notice.errorCode() == null ? "desconhecido" : notice.errorCode(),
                notice.errorMessage() == null ? "nao informado" : notice.errorMessage(),
                notice.attempts(),
                notice.failedAt() == null ? "nao informado" : notice.failedAt());
    }
}
