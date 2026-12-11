package br.com.fiap.fiapx.notification.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FailureReasonTest {

    @Test
    void describes_every_code_the_worker_publishes() {
        assertTrue(FailureReason.describe("NOT_A_VIDEO").contains("trilha de video"));
        assertTrue(FailureReason.describe("TOO_LONG").contains("duracao maxima"));
        assertTrue(FailureReason.describe("DOWNLOAD_FAILED").contains("ler o arquivo"));
        assertTrue(FailureReason.describe("EXTRACTION_FAILED").contains("extracao"));
        assertTrue(FailureReason.describe("RETRIES_EXHAUSTED").contains("todas as tentativas"));
        assertTrue(FailureReason.describe("ARCHIVE_FAILED").contains("compactacao"));
        assertTrue(FailureReason.describe("UPLOAD_FAILED").contains("gravado"));
    }

    @Test
    void a_code_the_notifier_does_not_know_falls_back_instead_of_breaking() {
        assertEquals(FailureReason.describe(null), FailureReason.describe("CODIGO_NOVO_DO_WORKER"));
        assertTrue(FailureReason.describe("CODIGO_NOVO_DO_WORKER").contains("erro inesperado"));
    }
}
