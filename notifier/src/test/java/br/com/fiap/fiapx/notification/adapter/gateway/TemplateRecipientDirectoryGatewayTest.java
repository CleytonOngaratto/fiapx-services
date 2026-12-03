package br.com.fiap.fiapx.notification.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TemplateRecipientDirectoryGatewayTest {

    private final TemplateRecipientDirectoryGateway gateway =
            new TemplateRecipientDirectoryGateway("fiapx.local");

    @Test
    void builds_the_address_from_the_owner_id() {
        assertEquals("rm368677@fiapx.local", gateway.emailOf("rm368677"));
    }

    @Test
    void normalises_the_case_of_the_local_part() {
        assertEquals("rm368677@fiapx.local", gateway.emailOf("RM368677"));
    }
}
