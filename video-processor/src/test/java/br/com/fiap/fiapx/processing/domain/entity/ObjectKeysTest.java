package br.com.fiap.fiapx.processing.domain.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ObjectKeysTest {

    @Test
    void zip_key_is_scoped_by_owner_and_video() {
        assertEquals("zips/rm368677/abc/frames.zip", ObjectKeys.zipKey("rm368677", "abc"));
    }

    @Test
    void rejects_missing_owner_or_video() {
        assertThrows(IllegalArgumentException.class, () -> ObjectKeys.zipKey(" ", "abc"));
        assertThrows(IllegalArgumentException.class, () -> ObjectKeys.zipKey("rm368677", null));
    }
}
