package br.com.fiap.fiapx.notification.infrastructure.config;

import br.com.fiap.fiapx.notification.usecase.interactor.NotifyFailureInteractor;
import br.com.fiap.fiapx.notification.usecase.port.in.NotifyFailureUseCase;
import br.com.fiap.fiapx.notification.usecase.port.out.MailSenderPort;
import br.com.fiap.fiapx.notification.usecase.port.out.RecipientDirectoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

@ApplicationScoped
public class NotifierModuleConfig {

    @Produces
    @ApplicationScoped
    public NotifyFailureUseCase notifyFailure(MailSenderPort mail, RecipientDirectoryPort recipients) {
        return new NotifyFailureInteractor(mail, recipients);
    }
}
