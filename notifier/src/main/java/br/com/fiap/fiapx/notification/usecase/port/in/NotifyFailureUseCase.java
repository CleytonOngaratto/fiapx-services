package br.com.fiap.fiapx.notification.usecase.port.in;

import br.com.fiap.fiapx.notification.domain.entity.FailureNotice;

public interface NotifyFailureUseCase {

    void notifyFailure(FailureNotice notice);
}
