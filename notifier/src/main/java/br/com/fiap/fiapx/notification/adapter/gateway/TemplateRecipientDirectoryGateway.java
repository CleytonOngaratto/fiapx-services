package br.com.fiap.fiapx.notification.adapter.gateway;

import br.com.fiap.fiapx.notification.usecase.port.out.RecipientDirectoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Locale;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class TemplateRecipientDirectoryGateway implements RecipientDirectoryPort {

    private final String domain;

    public TemplateRecipientDirectoryGateway(
            @ConfigProperty(name = "fiapx.notifier.recipient-domain") String domain) {
        this.domain = domain;
    }

    @Override
    public String emailOf(String ownerId) {
        return "%s@%s".formatted(ownerId.toLowerCase(Locale.ROOT), domain);
    }
}
