package br.com.fiap.fiapx.processing.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ObjectExpirationTest {

    // O cabecalho exato que o S3 real devolveu no lab em 2026-12-05, com regra Days: 7.
    private static final String MEASURED =
            "expiry-date=\"Mon, 14 Dec 2026 00:00:00 GMT\", rule-id=\"expire-videos\"";

    @Test
    void reads_the_date_the_storage_annotated() {
        assertEquals(Instant.parse("2026-12-14T00:00:00Z"), ObjectExpiration.parse(MEASURED));
    }

    @Test
    void does_not_care_about_the_order_of_the_parameters() {
        assertEquals(Instant.parse("2026-12-14T00:00:00Z"), ObjectExpiration.parse(
                "rule-id=\"expire-videos\", expiry-date=\"Mon, 14 Dec 2026 00:00:00 GMT\""));
    }

    @Test
    void reports_nothing_when_the_storage_annotated_nothing() {
        assertNull(ObjectExpiration.parse(null));
    }

    @Test
    void reports_nothing_when_the_header_has_no_expiry_date() {
        assertNull(ObjectExpiration.parse("rule-id=\"expire-videos\""));
    }

    @Test
    void reports_nothing_when_the_date_is_not_rfc_1123() {
        assertNull(ObjectExpiration.parse("expiry-date=\"2026-12-14T00:00:00Z\""));
    }
}
