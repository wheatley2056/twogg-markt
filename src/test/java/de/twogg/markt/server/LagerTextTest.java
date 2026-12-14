package de.twogg.markt.server;

import de.twogg.markt.core.Laden;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link LagerService}: Lieferzeit als Text („jeden Sonntag 06:00“, nächster Termin in der Zeitzone des Ladens). */
class LagerTextTest {
    private static Laden laden(String day, String time) {
        Laden l = new Laden();
        l.deliveryDay = day;
        l.deliveryTime = time;
        l.zone = "Europe/Berlin";
        return l;
    }

    @Test
    void wochentagUndUhrzeit() {
        assertEquals("jeden Sonntag 06:00", LagerService.when(laden("SUNDAY", "06:00")));
        assertEquals("jeden Montag 06:00", LagerService.when(laden("kaputt", "25:99")), "Unlesbares fällt auf Montag 06:00 zurück");
    }

    @Test
    void naechsteLieferungInBerlinerZeit() {
        long samstagMittag = Instant.parse("2026-11-28T12:00:00Z").toEpochMilli();
        String text = LagerService.nextText(laden("SUNDAY", "06:00"), samstagMittag);
        assertTrue(text.startsWith("So") && text.contains(" 29.11. 06:00 "), text);
        assertTrue(text.endsWith("(in 17 Std 0 Min)"), text);
    }
}
