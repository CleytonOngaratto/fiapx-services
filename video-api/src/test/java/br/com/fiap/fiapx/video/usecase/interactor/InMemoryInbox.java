package br.com.fiap.fiapx.video.usecase.interactor;

import br.com.fiap.fiapx.video.usecase.port.out.InboxPort;
import java.util.HashSet;
import java.util.Set;

class InMemoryInbox implements InboxPort {

    private final Set<String> handled = new HashSet<>();

    @Override
    public boolean alreadyHandled(String messageId) {
        return handled.contains(messageId);
    }

    @Override
    public void record(String messageId) {
        handled.add(messageId);
    }
}
