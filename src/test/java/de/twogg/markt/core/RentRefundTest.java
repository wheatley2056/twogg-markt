package de.twogg.markt.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

/**
 * 0.7.1.s1: Erstattung beim Kündigen nach tatsächlich gezahltem Betrag und gebuchter Dauer. Ändert ein Admin danach Preis
 * oder Zeitraum, darf kein Geld aus dem Nichts entstehen.
 */
class RentRefundTest {
    private static final Gson GSON = new Gson();
    private static final long DAY = 1440 * MarketMath.MINUTE;
    private static final long NOW = 1_700_000_000_000L;

    /** Wie {@code StallService.refund} vor dem Prozentsatz. */
    private static long unused(Plot p, long now) {
        return MarketMath.unusedRent(p.rentPaid, p.rentMs, p.rentPeriodMs, p.rentedUntil, now);
    }

    private static Plot rented(long paid, int periods, long periodMs) {
        Plot p = new Plot();
        p.owner = "a";
        p.ownerName = "Anna";
        p.rentedUntil = MarketMath.extend(0, NOW, periods, periodMs);
        p.booked(paid, periods, periodMs, false);
        p.periodPaid = paid / periods;
        return p;
    }

    @Test
    void sameAsBeforeWithoutAdminChanges() {
        // 3 Tage à 1,5: direkt nach dem Mieten 2 ganze, nicht angefangene Tage → 3,0 (wie bisher 2 × 1,5)
        Plot p = rented(45, 3, DAY);
        assertEquals(30, unused(p, NOW + 1));
        assertEquals(2 * p.periodPaid, MarketMath.unusedPeriods(p.rentedUntil, NOW + 1, DAY) * p.periodPaid);
        assertEquals(15, unused(p, NOW + DAY + 1), "nach einem Tag: noch einer");
        assertEquals(0, unused(p, NOW + 2 * DAY + 1), "angefangener letzter Tag zählt nicht");
        assertEquals(0, unused(p, p.rentedUntil + 1));
    }

    @Test
    void shorterPeriodByAdminCreatesNoMoney() {
        // 7 Tage à 1,5 = 10,5 gezahlt; Admin stellt den Zeitraum auf 1 Minute: bisher 10 079 × 1,5 = 15 118,5 zurück
        Plot p = rented(105, 7, DAY);
        int oldWay = MarketMath.unusedPeriods(p.rentedUntil, NOW + 1, MarketMath.MINUTE);
        assertTrue(oldWay * p.periodPaid > 10_000, "so sah die Lücke aus");
        long now = unused(p, NOW + 1);
        assertEquals(90, now, "6 ganze Tage von 7 → 9,0 – egal, was jetzt eingestellt ist");
        assertTrue(now <= p.rentPaid);
    }

    @Test
    void higherPriceThenExtendCreatesNoMoney() {
        // 6 Tage à 0,1 (0,6), Admin setzt den Preis auf 10, Verlängerung um 1 Tag für 10 → bisher 6 × 10 = 60 zurück
        Plot p = rented(6, 6, DAY);
        p.rentedUntil = MarketMath.extend(p.rentedUntil, NOW + 1, 1, DAY);
        p.booked(100, 1, DAY, true);
        p.periodPaid = 100;
        assertEquals(106, p.rentPaid);
        assertEquals(7 * DAY, p.rentMs);
        long back = unused(p, NOW + 2);
        assertTrue(back < 106, "nie mehr als gezahlt: " + back);
        assertEquals(106 * 6 / 7, back, "anteilig: 6 von 7 Tagen");
        assertTrue(MarketMath.unusedPeriods(p.rentedUntil, NOW + 2, DAY) * p.periodPaid > p.rentPaid, "bisherige Rechnung lag darüber");
    }

    @Test
    void longerPeriodByAdminRefundsLess() {
        // gebucht mit 1-Tag-Zeiträumen; Zeitraum später 1 Woche – gerechnet wird mit dem gespeicherten Tag
        Plot p = rented(70, 7, DAY);
        assertEquals(60, unused(p, NOW + 1));
        // Verlängerung mit dem neuen, längeren Zeitraum: Abrundung auf den längeren (konservativ)
        p.rentedUntil = MarketMath.extend(p.rentedUntil, NOW + 1, 1, 7 * DAY);
        p.booked(10, 1, 7 * DAY, true);
        assertEquals(7 * DAY, p.rentPeriodMs);
        long back = unused(p, NOW + 1);
        assertTrue(back <= 80 * 7 / 14, "höchstens die Hälfte: " + back);
    }

    @Test
    void neverAboveWhatWasPaid() {
        assertEquals(50, MarketMath.unusedRent(50, DAY, 0, NOW + 100 * DAY, NOW), "Restzeit länger als bezahlt: höchstens gezahlt");
        assertEquals(0, MarketMath.unusedRent(0, DAY, DAY, NOW + 5 * DAY, NOW));
        assertEquals(0, MarketMath.unusedRent(-1, DAY, DAY, NOW + 5 * DAY, NOW), "Altbestand ohne Umrechnung: nichts");
        assertEquals(0, MarketMath.unusedRent(50, 0, DAY, NOW + 5 * DAY, NOW));
        // große Werte laufen nicht über
        long big = 9_000_000_000_000L;
        assertEquals(big / 2, MarketMath.unusedRent(big, 2_000_000_000_000L, 0, NOW + 1_000_000_000_000L, NOW));
    }

    @Test
    void freeAssignmentThenPaidExtensionRefundsOnlyThePaidPart() {
        // Admin vergibt 5 Tage ohne Bezahlung (alles 0), dann verlängert der Mieter 1 Tag für 1,5
        Plot p = new Plot();
        p.owner = "a";
        p.rentPaid = 0;
        p.rentedUntil = MarketMath.extend(0, NOW, 5, DAY);
        p.rentedUntil = MarketMath.extend(p.rentedUntil, NOW, 1, DAY);
        p.booked(15, 1, DAY, true);
        assertEquals(15, p.rentPaid);
        assertEquals(DAY, p.rentMs);
        assertEquals(15, unused(p, NOW + 1), "nur der bezahlte Tag, nicht die geschenkten");
    }

    @Test
    void oldWorldDataIsConvertedConservativelyOnce() {
        long until = NOW + 3 * DAY + 5 * MarketMath.MINUTE;
        Plot p = GSON.fromJson("{\"id\": \"x\", \"owner\": \"a\", \"rentedUntil\": " + until + ", \"periodPaid\": 15}", Plot.class);
        assertEquals(-1, p.rentPaid, "Feld fehlt in alten Weltdaten");
        assertTrue(p.migrateRent(NOW, DAY));
        assertEquals(45, p.rentPaid, "3 ganze Tage × 1,5 – genau die bisherige Erstattung");
        assertEquals(45, unused(p, NOW));
        assertFalse(p.migrateRent(NOW, MarketMath.MINUTE), "nur einmal – ein späterer Admin-Zeitraum ändert nichts");
        assertEquals(45, p.rentPaid);
        assertEquals(30, unused(p, NOW + DAY), "nach einem Tag einer weniger");
        assertEquals(45, unused(p, NOW + 1), "nie mehr als umgerechnet");
        // gespeichert und neu gelesen: bleibt
        Plot again = GSON.fromJson(GSON.toJson(p), Plot.class);
        assertFalse(again.migrateRent(NOW, MarketMath.MINUTE));
        assertEquals(45, again.rentPaid);
    }

    @Test
    void oldFreeOrBoughtPlotsGetNothingToRefund() {
        Plot free = GSON.fromJson("{\"id\": \"f\"}", Plot.class);
        assertTrue(free.migrateRent(NOW, DAY));
        assertEquals(0, free.rentPaid);
        Plot bought = GSON.fromJson("{\"id\": \"b\", \"owner\": \"a\", \"bought\": true, \"boughtFor\": 4000}", Plot.class);
        assertTrue(bought.migrateRent(NOW, DAY));
        assertEquals(0, bought.rentPaid);
        Plot expired = GSON.fromJson("{\"id\": \"e\", \"owner\": \"a\", \"rentedUntil\": " + (NOW - 1) + ", \"periodPaid\": 15}", Plot.class);
        assertTrue(expired.migrateRent(NOW, DAY));
        assertEquals(0, expired.rentPaid);
    }

    @Test
    void releaseClearsPaidRent() {
        Plot p = rented(45, 3, DAY);
        p.release();
        assertEquals(0, p.rentPaid);
        assertEquals(0, p.rentMs);
        assertEquals(0, p.rentPeriodMs);
    }
}
