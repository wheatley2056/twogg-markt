package de.twogg.markt.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Brandts Werkstatt (seit 0.6.1.s1): Material, Gebühr nach Abnutzung, Limit, Wartezeit mit fester Uhr, Werkstattmarken. */
class WerkstattTest {
    private static final MarktConfig.Werkstatt C = new MarktConfig.Werkstatt();

    @Test
    void materialFromItemId() {
        assertEquals("holz", Werkstatt.material("minecraft:wooden_pickaxe", C.items));
        assertEquals("stein", Werkstatt.material("minecraft:stone_axe", C.items));
        assertEquals("leder", Werkstatt.material("minecraft:leather_boots", C.items));
        assertEquals("gold", Werkstatt.material("minecraft:golden_helmet", C.items));
        assertEquals("kupfer", Werkstatt.material("minecraft:copper_sword", C.items));
        assertEquals("eisen", Werkstatt.material("minecraft:iron_shovel", C.items));
        assertEquals("kette", Werkstatt.material("minecraft:chainmail_chestplate", C.items));
        assertEquals("diamant", Werkstatt.material("minecraft:diamond_pickaxe", C.items));
        assertEquals("netherit", Werkstatt.material("minecraft:netherite_leggings", C.items));
        // ohne Material im Namen: eigene Zuordnung, sonst „sonst“
        assertEquals("holz", Werkstatt.material("minecraft:bow", C.items));
        assertEquals("diamant", Werkstatt.material("minecraft:elytra", C.items));
        assertEquals("diamant", Werkstatt.material("minecraft:trident", C.items));
        assertEquals("eisen", Werkstatt.material("minecraft:turtle_helmet", C.items));
        assertEquals(Werkstatt.SONST, Werkstatt.material("somemod:platinum_hammer", C.items));
        assertEquals(Werkstatt.SONST, Werkstatt.material(null, null));
    }

    @Test
    void baseFeesFromTheTemplate() {
        // seit 0.7.0 halb so teuer
        assertEquals(0.5, Werkstatt.base("holz", C.base));
        assertEquals(0.5, Werkstatt.base("stein", C.base));
        assertEquals(0.5, Werkstatt.base("leder", C.base));
        assertEquals(0.5, Werkstatt.base("gold", C.base));
        assertEquals(0.75, Werkstatt.base("kupfer", C.base));
        assertEquals(1.0, Werkstatt.base("eisen", C.base));
        assertEquals(1.0, Werkstatt.base("kette", C.base));
        assertEquals(2.0, Werkstatt.base("diamant", C.base));
        assertEquals(3.0, Werkstatt.base("netherit", C.base));
        assertEquals(1.0, Werkstatt.base("unbekannt", C.base), "unbekanntes Material → sonst");
        assertEquals(1.0, C.wearFactor);
        assertEquals(25.0, C.enchantedPercent);
    }

    @Test
    void feeGrowsWithWearUpToTwiceTheBase() {
        // Formel mit beliebigen Werten: Grundgebühr + bis zu wearFactor × Grundgebühr anteilig
        assertEquals(20, Werkstatt.fee(2.0, 1, 1_000_000, false, 2.0, 50), "kaum abgenutzt ≈ Grundgebühr");
        assertEquals(40, Werkstatt.fee(2.0, 125, 250, false, 2.0, 50), "halb abgenutzt = 2 × Grundgebühr");
        assertEquals(60, Werkstatt.fee(2.0, 250, 250, false, 2.0, 50), "ganz abgenutzt = 3 × Grundgebühr");
        assertEquals(36, Werkstatt.fee(2.0, 100, 250, false, 2.0, 50), "40 % → 2 × 1,8 = 3,6 (ohne Gleitkomma-Rest)");
        assertEquals(60, Werkstatt.fee(2.0, 125, 250, true, 2.0, 50));
        // Standardwerte seit 0.7.0: Diamantspitzhacke zu 65 % abgenutzt → 2 × 1,65 = 3,3; verzaubert × 1,25 = 4,125 → 4,1
        int d65 = (int) Math.round(1561 * 0.65);
        assertEquals(65, Werkstatt.wearPercent(d65, 1561));
        assertEquals(33, Werkstatt.fee(C, "minecraft:diamond_pickaxe", d65, 1561, false));
        assertEquals(41, Werkstatt.fee(C, "minecraft:diamond_pickaxe", d65, 1561, true));
        // Netherit-Schwert ganz abgenutzt, verzaubert: 3 × 2 × 1,25 = 7,5
        assertEquals(75, Werkstatt.fee(C, "minecraft:netherite_sword", 2031, 2031, true));
        // Prüfstück im Client-Test: Diamantspitzhacke 700/1561, verzaubert → 2 × 1,4484 × 1,25 = 3,62 → 3,6
        assertEquals(36, Werkstatt.fee(C, "minecraft:diamond_pickaxe", 700, 1561, true));
        // halb abgenutzte Eisenspitzhacke: 1 × 1,5 = 1,5
        assertEquals(15, Werkstatt.fee(C, "minecraft:iron_pickaxe", 125, 250, false));
        // Holz kaum: 0,5 × (1 + 1/59) = 0,51 → 0,5
        assertEquals(5, Werkstatt.fee(C, "minecraft:wooden_hoe", 1, 59, false));
        assertEquals(1, Werkstatt.fee(0.0, 5, 10, false, 2, 50), "Gebühr 0 im Material → mindestens 0,1");
    }

    @Test
    void cursesAloneAreNotEnchanted() {
        assertFalse(Werkstatt.enchanted(0, 0));
        assertFalse(Werkstatt.enchanted(1, 1), "nur Fluch des Verschwindens");
        assertFalse(Werkstatt.enchanted(2, 2), "Fluch des Verschwindens + Fluch der Bindung");
        assertTrue(Werkstatt.enchanted(2, 1), "Effizienz + Fluch");
        assertTrue(Werkstatt.enchanted(1, 0));
    }

    @Test
    void undamagedOrUnbreakableIsRefused() {
        assertFalse(Werkstatt.repairable(0, 250));
        assertFalse(Werkstatt.repairable(5, 0));
        assertTrue(Werkstatt.repairable(1, 250));
        assertEquals(0, Werkstatt.fee(C, "minecraft:iron_pickaxe", 0, 250, true));
        assertEquals(0, Werkstatt.wearPercent(0, 0));
        assertEquals(40, Werkstatt.wearPercent(100, 250));
    }

    @Test
    void atMostThreeOrdersAndReadyAfterAnHour() {
        long t0 = 1_700_000_000_000L;
        long hour = 60 * 60_000L;
        Werkstatt.Kunde k = new Werkstatt.Kunde();
        assertTrue(Werkstatt.hasRoom(null, 3));
        for (int i = 0; i < 3; i++) {
            assertTrue(Werkstatt.hasRoom(k, C.maxOrders), "Platz für Auftrag " + (i + 1));
            Werkstatt.Auftrag a = new Werkstatt.Auftrag();
            a.id = "r" + i;
            a.created = t0 + i * 60_000L;
            a.readyAt = a.created + hour;
            k.auftraege.add(a);
        }
        assertFalse(Werkstatt.hasRoom(k, C.maxOrders), "der vierte wird abgelehnt");
        // Uhr: kurz vor einer Stunde nichts fertig
        assertTrue(Werkstatt.ready(k, t0 + hour - 1).isEmpty());
        assertEquals("unter 1 Min", Werkstatt.remainingText(k.auftraege.getFirst().remaining(t0 + hour - 1)));
        assertEquals("60 Min", Werkstatt.remainingText(k.auftraege.getFirst().remaining(t0)));
        // nach einer Stunde der erste, dann die anderen
        assertEquals(List.of("r0"), Werkstatt.ready(k, t0 + hour).stream().map(a -> a.id).toList());
        assertEquals(1, Werkstatt.due(k, t0 + hour).size());
        k.auftraege.getFirst().notified = true;
        assertTrue(Werkstatt.due(k, t0 + hour).isEmpty(), "gemeldet wird nur einmal");
        assertEquals(1, Werkstatt.ready(k, t0 + hour).size(), "abholbar bleibt er");
        assertEquals(3, Werkstatt.ready(k, t0 + hour + 2 * 60_000L).size());
        // fertige, nicht abgeholte zählen weiter zum Limit
        assertFalse(Werkstatt.hasRoom(k, C.maxOrders));
        k.auftraege.removeFirst();
        assertTrue(Werkstatt.hasRoom(k, C.maxOrders));
        assertEquals("2 Std 30 Min", Werkstatt.remainingText(150 * 60_000L));
        assertEquals("fertig", Werkstatt.remainingText(0));
    }

    @Test
    void tokensCountOncePerKey() {
        Werkstatt.Kunde k = new Werkstatt.Kunde();
        assertFalse(k.useMarke(), "ohne Marke nichts einzulösen");
        assertTrue(k.grant("icebreaker:2026-11-29"));
        assertFalse(k.grant("icebreaker:2026-11-29"), "derselbe Schichttag zählt nur einmal");
        assertEquals(1, k.marken);
        assertTrue(k.grant("icebreaker:2026-11-30"));
        assertTrue(k.grant(null), "ohne Schlüssel immer (Admin)");
        assertEquals(3, k.marken);
        assertTrue(k.useMarke());
        assertEquals(2, k.marken);
        for (int i = 0; i < 100; i++) k.grant("k" + i);
        assertEquals(Werkstatt.KEYS, k.markenKeys.size(), "Schlüsselliste bleibt begrenzt");
        assertFalse(k.grant("k99"), "jüngste Schlüssel bleiben gemerkt");
    }

    @Test
    void brandtSpeaksGerman() {
        Werkstatt.Noun n = Werkstatt.noun("minecraft:diamond_pickaxe");
        assertEquals("Deine Spitzhacke ist … sie", n.possessive() + " " + n.word() + " " + n.verb() + " … " + n.pronoun());
        assertEquals("Dein Helm … ihn", Werkstatt.noun("minecraft:iron_helmet").possessive() + " Helm … " + Werkstatt.noun("minecraft:iron_helmet").pronoun());
        assertEquals("sind", Werkstatt.noun("minecraft:leather_boots").verb());
        assertEquals("es", Werkstatt.noun("minecraft:golden_sword").pronoun());
        assertEquals("Axt", Werkstatt.noun("minecraft:netherite_axe").word(), "_axe, nicht _pickaxe");
        assertFalse(Werkstatt.noun("somemod:thing").known());
    }

    @Test
    void configSectionSurvivesGsonAndSanitize() {
        Gson g = new Gson();
        // ältere Datei ohne Abschnitt: Standardwerte
        MarktConfig old = g.fromJson("{\"configVersion\":2}", MarktConfig.class);
        old.sanitize();
        assertEquals(60, old.werkstatt.minutes);
        assertEquals(3, old.werkstatt.maxOrders);
        assertEquals(3.0, old.werkstatt.base.get("netherit"));
        // Unsinn wird begrenzt
        MarktConfig bad = g.fromJson("{\"werkstatt\":{\"minutes\":0,\"maxOrders\":-4,\"wearFactor\":-1,\"base\":{\"eisen\":-3},\"npc\":\"\"}}", MarktConfig.class);
        bad.sanitize();
        assertEquals(1, bad.werkstatt.minutes);
        assertEquals(1, bad.werkstatt.maxOrders);
        assertEquals(0.0, bad.werkstatt.wearFactor);
        assertEquals(0.0, bad.werkstatt.base.get("eisen"));
        assertEquals("Brandt", bad.werkstatt.npc);
        assertEquals(1.0, Werkstatt.base("diamant", bad.werkstatt.base), "fehlt im eigenen Abschnitt → 1");
        assertTrue(JsonParser.parseString(new Gson().toJson(MarktConfig.defaults())).getAsJsonObject().has("werkstatt"));
    }

    @Test
    void worldDataKeepsOrdersThroughSaveAndLoad() {
        MarktData d = new MarktData();
        Werkstatt.Kunde k = new Werkstatt.Kunde();
        k.name = "Alex";
        k.marken = 2;
        Werkstatt.Auftrag a = new Werkstatt.Auftrag();
        a.item = JsonParser.parseString("{\"id\":\"minecraft:iron_pickaxe\",\"count\":1,\"components\":{\"minecraft:damage\":100}}");
        a.itemId = "minecraft:iron_pickaxe";
        a.readyAt = 123;
        k.auftraege.add(a);
        Werkstatt.Auftrag broken = new Werkstatt.Auftrag();
        k.auftraege.add(broken);   // ohne Stapel: fällt beim Laden weg
        d.werkstatt.put("00000000-0000-0000-0000-000000000001", k);
        String json = de.twogg.markt.data.Store.GSON.toJson(d);
        MarktData back = de.twogg.markt.data.Store.GSON.fromJson(json, MarktData.class);
        back.sanitize();
        Werkstatt.Kunde kb = back.werkstatt.get("00000000-0000-0000-0000-000000000001");
        assertEquals(2, kb.marken);
        assertEquals(1, kb.auftraege.size());
        assertEquals(a.item, kb.auftraege.getFirst().item);
        assertFalse(kb.auftraege.getFirst().id.isBlank(), "fehlende ID wird vergeben");
        MarktData empty = de.twogg.markt.data.Store.GSON.fromJson("{}", MarktData.class);
        empty.sanitize();
        assertTrue(empty.werkstatt.isEmpty());
    }
}
