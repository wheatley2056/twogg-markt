package de.twogg.markt.server;

import de.twogg.markt.net.Screens;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Sessions#throttled}: welche Aktionen zentral dem Mindestabstand unterliegen. */
class SessionsTest {
    @Test
    void bezahlteAktionenGedrosselt() {
        assertTrue(Sessions.throttled(Screens.LOTTERY, "buy"));
        assertTrue(Sessions.throttled(Screens.LADEN, "repair"));
        assertTrue(Sessions.throttled(Screens.LADEN, "buy"));
        assertTrue(Sessions.throttled(Screens.LADEN, "sell"));
        assertTrue(Sessions.throttled(Screens.MARKET, "buy_counter"));
        assertTrue(Sessions.throttled(Screens.SHOP, "collect"));
        assertTrue(Sessions.throttled(Screens.BUYER, "sell"));
        assertTrue(Sessions.throttled(Screens.BOARD, "pickup"));
    }

    @Test
    void anzeigenUndEinstellungenNicht() {
        assertFalse(Sessions.throttled(Screens.LADEN, "refresh"));
        assertFalse(Sessions.throttled(Screens.LADEN, "pet_buy"));
        assertFalse(Sessions.throttled(Screens.SHOP, "offer_edit"));
        assertFalse(Sessions.throttled(Screens.LOTTERY, "take"));
        assertFalse(Sessions.throttled(Screens.ADMIN, "event_start"));
        assertFalse(Sessions.throttled(Screens.BUYER, "buy"));
    }
}
