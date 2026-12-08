package br.com.fiap.fiapx.identity.adapter.gateway;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BcryptPasswordHasherTest {

    private final BcryptPasswordHasher hasher = new BcryptPasswordHasher();

    @Test
    void accepts_the_password_it_hashed() {
        String hash = hasher.hash("segredo123");

        assertNotEquals("segredo123", hash);
        assertTrue(hasher.matches("segredo123", hash));
    }

    @Test
    void refuses_a_different_password() {
        assertFalse(hasher.matches("outra-senha", hasher.hash("segredo123")));
    }

    @Test
    void salts_so_the_same_password_hashes_differently_every_time() {
        assertNotEquals(hasher.hash("segredo123"), hasher.hash("segredo123"));
    }
}
