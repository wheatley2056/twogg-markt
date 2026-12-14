package de.twogg.markt.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import de.twogg.markt.core.Tierheim.Art;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Brandts Tierheim (seit 0.6.1.s2): Preise, Wochengrenze mit Sommer-/Winterzeit, 1 pro Woche, höchstens 3, Name, Schlüssel. */
class TierheimTest {
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalTime FIVE = LocalTime.of(5, 0);

    private static long at(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    private static String week(String iso) {
        return Tierheim.weekKey(at(iso), DayOfWeek.MONDAY, FIVE, BERLIN);
    }

    @Test
    void defaultPricesAndArten() {
        TierheimConfig c = new TierheimConfig();
        assertEquals(200, Tierheim.clampedPriceTenths(c.art(Art.KATZE).price));
        assertEquals(300, Tierheim.clampedPriceTenths(c.art(Art.HUND).price));
        assertEquals(200, Tierheim.clampedPriceTenths(c.art(Art.PAPAGEI).price));
        assertEquals(200, Tierheim.clampedPriceTenths(c.art(Art.AXOLOTL).price));
        assertEquals(150, Tierheim.clampedPriceTenths(c.art(Art.FROSCH).price));
        assertEquals(150, Tierheim.clampedPriceTenths(c.art(Art.HASE).price));
        assertTrue(c.enabled && c.onlyAtNpc);
        assertEquals(1, c.perWeek);
        assertEquals(3, c.maxPets);
        assertEquals("montag", c.weekStart);
        assertEquals(120, c.offerSeconds);
        for (Art a : Art.values()) {
            assertTrue(c.art(a).enabled, a.key);
            assertEquals(a.label, c.art(a).name);
        }
        assertEquals(0, Tierheim.clampedPriceTenths(-5));
        assertEquals(0, Tierheim.clampedPriceTenths(Double.NaN));
        assertEquals(125, Tierheim.clampedPriceTenths(12.5));
        // Absichtlich anders als MarketMath.tenths: nie negativ, und knapp unter einer halben Stelle rundet der Zuschlag auf
        assertEquals(1, Tierheim.clampedPriceTenths(0.04999999999995));
        assertEquals(0, MarketMath.tenths(0.04999999999995));
        assertEquals(-50, MarketMath.tenths(-5));
        assertEquals(12, Tierheim.clampedPriceTenths(1.15));
        assertEquals(12, MarketMath.tenths(1.15));
    }

    @Test
    void variantsWithGermanNames() {
        assertEquals(11, Art.KATZE.varianten.size());
        assertEquals(9, Art.HUND.varianten.size());
        assertEquals(5, Art.PAPAGEI.varianten.size());
        assertEquals(5, Art.AXOLOTL.varianten.size());
        assertEquals(3, Art.FROSCH.varianten.size());
        assertEquals(6, Art.HASE.varianten.size());
        for (Art a : Art.values()) {
            Set<String> keys = new HashSet<>(), mc = new HashSet<>();
            for (Tierheim.Variante v : a.varianten) {
                assertTrue(v.key().matches("[a-z]+"), a.key + " " + v.key());
                assertFalse(v.label().isBlank());
                assertTrue(keys.add(v.key()), "doppelt: " + v.key());
                assertTrue(mc.add(v.mc()), "doppelt: " + v.mc());
            }
            assertSame(a, Art.of(a.key.toUpperCase()));
        }
        assertEquals("all_black", Art.KATZE.variante("schwarz").mc());
        assertEquals("black", Art.KATZE.variante("schwarzweiss").mc(), "Vanilla „black“ ist die Smokingkatze");
        assertNull(Art.HASE.byMc("evil"), "Killerkaninchen gibt es nicht");
        assertNull(Art.KATZE.variante("lila"));
        assertNull(Art.of("drache"));
        assertTrue(Art.KATZE.tamable && Art.HUND.tamable && Art.PAPAGEI.tamable);
        assertTrue(Art.FROSCH.leashed() && Art.HASE.leashed() && !Art.KATZE.leashed());
        assertTrue(Art.AXOLOTL.bucket() && !Art.AXOLOTL.tamable);
    }

    @Test
    void weekStartsMondayFiveBerlinWinterAndSummer() {
        // Winterzeit (MEZ, UTC+1): Montag 30.11.2026 05:00 = 04:00 UTC
        assertEquals("2026-11-23", week("2026-11-30T03:59:59Z"), "Montag 04:59 gehört noch zur alten Woche");
        assertEquals("2026-11-30", week("2026-11-30T04:00:00Z"));
        assertEquals("2026-11-23", week("2026-11-30T02:00:00Z"), "Montag 03:00");
        assertEquals("2026-11-30", week("2026-12-07T03:59:00Z"), "Sonntagnacht/Montagfrüh vor 05:00");
        // Sommerzeit (MESZ, UTC+2): Montag 30.3.2026 05:00 = 03:00 UTC (Umstellung war Sonntag 29.3.)
        assertEquals("2026-03-23", week("2026-03-30T02:59:59Z"));
        assertEquals("2026-03-30", week("2026-03-30T03:00:00Z"));
        // zurück auf Winterzeit: Sonntag 25.10.2026; Montag 26.10. 05:00 = 04:00 UTC
        assertEquals("2026-10-19", week("2026-10-26T03:59:59Z"));
        assertEquals("2026-10-26", week("2026-10-26T04:00:00Z"));
        // nächste Woche + Anzeige
        long next = Tierheim.nextWeek(at("2026-12-02T12:00:00Z"), DayOfWeek.MONDAY, FIVE, BERLIN);
        assertEquals(at("2026-12-07T04:00:00Z"), next);
        assertEquals("Montag, 7.12., 05:00 Uhr", Tierheim.when(next, BERLIN));
        assertEquals("Montag, 30.3., 05:00 Uhr", Tierheim.when(Tierheim.nextWeek(at("2026-03-28T12:00:00Z"), DayOfWeek.MONDAY, FIVE, BERLIN), BERLIN));
        assertEquals(DayOfWeek.SUNDAY, Restock.day("Sonntag", DayOfWeek.MONDAY));
        assertEquals(DayOfWeek.MONDAY, Restock.day("quatsch", DayOfWeek.MONDAY));
    }

    private static Tierheim.Tier tier(int n) {
        return new Tierheim.Tier("t" + n, Art.KATZE, Art.KATZE.variante("schwarz"), "Mieze" + n, "", 0, 200);
    }

    @Test
    void onePerWeekAndAtMostThreeLiving() {
        Tierheim.Halter h = new Tierheim.Halter();
        String w1 = "2026-11-30", w2 = "2026-12-07", w3 = "2026-12-14", w4 = "2026-12-21";
        assertNull(Tierheim.blocker(null, w1, 1, 3));
        assertNull(Tierheim.blocker(h, w1, 1, 3));
        assertEquals(1, Tierheim.left(h, w1, 1));
        h.add(w1, tier(1));
        assertEquals(Tierheim.Block.WEEK, Tierheim.blocker(h, w1, 1, 3), "zweite Adoption in derselben Woche");
        assertEquals(0, Tierheim.left(h, w1, 1));
        assertNull(Tierheim.blocker(h, w1, 2, 3), "mit perWeek = 2 geht eine zweite");
        assertNull(Tierheim.blocker(h, w2, 1, 3), "neue Woche");
        h.add(w2, tier(2));
        h.add(w3, tier(3));
        assertEquals(Tierheim.Block.FULL, Tierheim.blocker(h, w4, 1, 3), "drei lebende – kein viertes, auch in neuer Woche");
        // eins stirbt → wieder Platz
        h.tiere.remove(h.tier("t2"));
        assertNull(Tierheim.blocker(h, w4, 1, 3));
        assertEquals(3, h.total);
        assertEquals(1, h.adoptedIn(w3));
        assertEquals(0, h.adoptedIn(w4));
        // Admin setzt die Woche zurück
        assertTrue(h.resetWeek());
        assertNull(Tierheim.blocker(h, w3, 1, 3));
        assertFalse(h.resetWeek());
        // Suche nach Kennung oder Name
        assertEquals("t3", h.find("mieze3").id);
        assertEquals("t1", h.find("t1").id);
        assertNull(h.find("t2"));
        assertEquals("Katze, schwarz", h.tier("t1").describe());
    }

    @Test
    void namesAreChecked() {
        assertNull(Tierheim.nameProblem("Mieze"));
        assertNull(Tierheim.nameProblem("Herr Müller-O'Brien"));
        assertNull(Tierheim.nameProblem("Bello 2"));
        assertNull(Tierheim.nameProblem("ÄÖÜäöüß"));
        assertEquals("Mieze Maus", Tierheim.cleanName("  Mieze   Maus "));
        assertNotNull(Tierheim.nameProblem(""));
        assertNotNull(Tierheim.nameProblem("   "));
        assertNotNull(Tierheim.nameProblem(null));
        assertNull(Tierheim.nameProblem("a".repeat(24)));
        assertNotNull(Tierheim.nameProblem("a".repeat(25)));
        assertTrue(Tierheim.nameProblem("§cRot").contains("Formatcodes"));
        assertNotNull(Tierheim.nameProblem("Mie\u0007ze"), "Steuerzeichen");
        assertNotNull(Tierheim.nameProblem("Mie​ze"), "unsichtbares Zeichen");
        assertNotNull(Tierheim.nameProblem("Mi\nze"));
        assertNotNull(Tierheim.nameProblem("Mieze!"));
        assertNotNull(Tierheim.nameProblem("Mieze 🐱"), "Emoji");
        assertNotNull(Tierheim.nameProblem("{\"text\":\"x\"}"));
    }

    private static Tierheim.Offer offer(String token, long expires) {
        return new Tierheim.Offer(token, expires, "minecraft:overworld", 0.5, 64, 0.5, Art.KATZE, Art.KATZE.variante("schwarz"), null);
    }

    @Test
    void tokensWrongExpiredFarOnce() {
        long now = 1_000_000;
        Tierheim.Offer o = offer("abc", now + 120_000);
        assertNull(Tierheim.offerProblem(o, "abc", now, "minecraft:overworld", 3, 64, 3, 8));
        assertEquals(Tierheim.OfferProblem.INVALID, Tierheim.offerProblem(o, "abd", now, "minecraft:overworld", 0, 64, 0, 8));
        assertEquals(Tierheim.OfferProblem.INVALID, Tierheim.offerProblem(null, "abc", now, "minecraft:overworld", 0, 64, 0, 8));
        assertEquals(Tierheim.OfferProblem.INVALID, Tierheim.offerProblem(o, null, now, "minecraft:overworld", 0, 64, 0, 8));
        assertEquals(Tierheim.OfferProblem.EXPIRED, Tierheim.offerProblem(o, "abc", now + 120_001, "minecraft:overworld", 0, 64, 0, 8));
        assertEquals(Tierheim.OfferProblem.FAR, Tierheim.offerProblem(o, "abc", now, "minecraft:overworld", 9, 64, 0.5, 8));
        assertEquals(Tierheim.OfferProblem.FAR, Tierheim.offerProblem(o, "abc", now, "minecraft:the_nether", 0.5, 64, 0.5, 8));
        assertNull(Tierheim.offerProblem(o, "abc", now, "minecraft:the_nether", 500, 64, 0.5, 0), "ohne onlyAtNpc kein Abstand");

        // Buch: falscher Schlüssel lässt den Schritt stehen, Kaufen verbraucht ihn
        Tierheim.OfferBook book = new Tierheim.OfferBook();
        book.put("p1", o);
        assertEquals(Tierheim.OfferProblem.INVALID, book.use("p2", "abc", now, "minecraft:overworld", 0, 64, 0, 8, true).problem(), "fremder Spieler");
        assertEquals(Tierheim.OfferProblem.INVALID, book.use("p1", "xyz", now, "minecraft:overworld", 0, 64, 0, 8, true).problem());
        assertSame(o, book.get("p1"));
        assertSame(o, book.use("p1", "abc", now, "minecraft:overworld", 0, 64, 0, 8, false).offer(), "Namensschritt verbraucht nicht");
        assertSame(o, book.use("p1", "abc", now, "minecraft:overworld", 0, 64, 0, 8, true).offer());
        assertEquals(Tierheim.OfferProblem.INVALID, book.use("p1", "abc", now, "minecraft:overworld", 0, 64, 0, 8, true).problem(), "nur einmal");
        // abgelaufen bzw. zu weit: verfällt
        book.put("p1", o);
        assertEquals(Tierheim.OfferProblem.EXPIRED, book.use("p1", "abc", now + 200_000, "minecraft:overworld", 0, 64, 0, 8, false).problem());
        assertNull(book.get("p1"));
        book.put("p1", o);
        assertEquals(Tierheim.OfferProblem.FAR, book.use("p1", "abc", now, "minecraft:overworld", 20, 64, 0, 8, false).problem());
        assertNull(book.get("p1"));
        // mit Namen: neuer Schlüssel
        Tierheim.Offer named = o.withName("def", now + 1, "Mieze");
        assertEquals("Mieze", named.name());
        assertEquals(Art.KATZE, named.art());
        assertEquals(o.x(), named.x());
    }

    @Test
    void ownerAndPetFromTags() {
        List<String> tags = List.of("foo", Tierheim.OWNER_TAG + "1234", Tierheim.PET_TAG + "t7");
        assertEquals("1234", Tierheim.ownerFromTags(tags));
        assertEquals("t7", Tierheim.petFromTags(tags));
        assertNull(Tierheim.ownerFromTags(List.of("twogg_markt.haustie")));
    }

    @Test
    void configSectionMissingOrBrokenIsRepaired() {
        Gson g = new Gson();
        // Datei von 0.6.1.s1: kein Abschnitt „tierheim“ → Standardwerte
        MarktConfig c = g.fromJson("{\"configVersion\":2,\"werkstatt\":{}}", MarktConfig.class);
        MarktConfigCheck.sanitize(c);
        assertNotNull(c.tierheim);
        assertEquals(6, c.tierheim.arten.size());
        assertEquals(30.0, c.tierheim.art(Art.HUND).price);
        // halber Abschnitt mit Unsinn
        c = g.fromJson("{\"tierheim\":{\"perWeek\":0,\"maxPets\":99,\"offerSeconds\":5,\"weekTime\":\"x\",\"zone\":\"Mars/Olymp\",\"npc\":\"\","
                + "\"arten\":{\"katze\":{\"price\":25.04},\"hund\":{\"price\":-3,\"enabled\":false},\"drache\":{\"price\":1},\"hase\":null}}}", MarktConfig.class);
        MarktConfigCheck.sanitize(c);
        TierheimConfig t = c.tierheim;
        assertEquals(1, t.perWeek);
        assertEquals(20, t.maxPets);
        assertEquals(30, t.offerSeconds);
        assertEquals("05:00", t.weekTime);
        assertEquals("Europe/Berlin", t.zone);
        assertEquals("Brandt", t.npc);
        assertEquals(25.0, t.art(Art.KATZE).price);
        assertEquals("Katze", t.art(Art.KATZE).name);
        assertTrue(t.art(Art.KATZE).enabled);
        assertEquals(0.0, t.art(Art.HUND).price);
        assertFalse(t.art(Art.HUND).enabled);
        assertEquals(15.0, t.art(Art.HASE).price, "fehlende Art mit Standardpreis ergänzt");
        assertFalse(t.arten.containsKey("drache"));
        assertEquals(6, t.arten.size());
    }

    @Test
    void worldDataSanitized() {
        Gson g = new Gson();
        MarktData d = g.fromJson("{\"tierheim\":{\"u1\":{\"name\":\"Anna\",\"week\":\"2026-11-30\",\"count\":1,\"tiere\":["
                + "{\"id\":\"\",\"art\":\"katze\",\"variante\":\"schwarz\",\"name\":\"Mieze\"},{\"art\":\"drache\"},null]},\"u2\":null}}", MarktData.class);
        d.sanitize();
        assertEquals(1, d.tierheim.size());
        Tierheim.Halter h = d.tierheim.get("u1");
        assertEquals(1, h.tiere.size());
        assertEquals("t1", h.tiere.getFirst().id);
        assertEquals("", h.tiere.getFirst().entity);
        assertEquals(2, d.nextPet);
        d = g.fromJson("{}", MarktData.class);
        d.sanitize();
        assertTrue(d.tierheim.isEmpty());
    }
}
