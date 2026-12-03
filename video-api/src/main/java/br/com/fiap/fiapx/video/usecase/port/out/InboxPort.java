package br.com.fiap.fiapx.video.usecase.port.out;

public interface InboxPort {

    boolean alreadyHandled(String messageId);

    void record(String messageId);
}
