package de.twogg.markt.core;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UuidsTest {
    private static final String A = "11111111-2222-3333-4444-555555555555";
    private static final String B = "66666666-7777-8888-9999-000000000000";

    @Test
    void parseGueltigUndUngueltig() {
        assertEquals(UUID.fromString(A), Uuids.parse(A));
        assertNull(Uuids.parse("kaputt"));
        assertNull(Uuids.parse(""));
    }

    @Test
    void byNameIgnoriertGrossKleinUndKaputteSchluessel() {
        Map<String, String> konten = new LinkedHashMap<>();
        konten.put("kaputt", "Anna");
        konten.put(A, "anna");
        konten.put(B, "Bert");
        assertEquals(UUID.fromString(A), Uuids.byName(konten, n -> n, "ANNA"));
        assertEquals(UUID.fromString(B), Uuids.byName(konten, n -> n, "bert"));
        assertNull(Uuids.byName(konten, n -> n, "Carla"));
    }
}
