package br.com.fiap.fiapx.notification.usecase.port.out;

public interface MailSenderPort {

    void send(Message message);

    record Message(String to, String subject, String body) {}
}
