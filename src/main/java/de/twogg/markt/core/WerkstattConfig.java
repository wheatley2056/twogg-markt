package de.twogg.markt.core;

/**
 * Brandts Werkstatt. Gebühr = {@link #base} des Materials × (1 + {@link #wearFactor} × Abnutzung), verzaubert
 * + {@link #enchantedPercent} %, auf 0,1 gerundet. Bedienung seit 0.7.0 im Reiter „Werkstatt“ von Brandts Fenster
 * ({@code markt werkstatt oeffnen {player}} für den Storyteller-NPC); Spieler mit älterem Client bekommen das Chat-Menü
 * ({@code /werkstatt}).
 */
public final class WerkstattConfig {
    public boolean enabled = true;
    /** Wartezeit in Minuten echter Zeit, bis ein Auftrag fertig ist (1 … 10080). */
    public int minutes = 60;
    /** Höchstens so viele Aufträge je Spieler gleichzeitig (fertige, nicht abgeholte zählen mit). */
    public int maxOrders = 3;
    /**
     * Grundgebühr in Coins je Material. Schlüssel: {@code holz}, {@code stein}, {@code leder}, {@code gold},
     * {@code kupfer}, {@code eisen}, {@code kette}, {@code diamant}, {@code netherit} (am Namen der Item-ID erkannt,
     * z. B. {@code minecraft:iron_pickaxe} → eisen) und {@code sonst} für alles andere.
     */
    public java.util.Map<String, Double> base = defaultBase();
    /** Eigene Zuordnung Item-ID → Material für Teile ohne Material im Namen (Bogen, Dreizack, Elytren …). */
    public java.util.Map<String, String> items = defaultItems();
    /** Abnutzungszuschlag: bei völlig abgenutztem Teil kommt so viel mal die Grundgebühr dazu (anteilig). Seit 0.7.0 1 (vorher 2). */
    public double wearFactor = 1.0;
    /** Zuschlag in Prozent für verzauberte Teile (nur echte Verzauberungen, Flüche zählen nicht). Seit 0.7.0 25 (vorher 50). */
    public double enchantedPercent = 25.0;
    /**
     * Abgeben und Abholen nur bei Brandt: nachdem der NPC {@code markt werkstatt oeffnen {player}} (oder Brandts
     * Laden) geöffnet hat und höchstens 8 Blöcke davon entfernt. {@code false} = überall per {@code /werkstatt}.
     */
    public boolean onlyAtNpc = true;
    /** Werkstattmarken (für geleistete Schichten, über TwoGG Icebreaker) annehmen. */
    public boolean tokens = true;
    /** Hat der Spieler eine Marke, wird sie beim Abgeben ohne Rückfrage eingelöst ({@code false}: Brandt fragt). */
    public boolean tokenAuto = false;
    /** Name des NPC in den Meldungen. */
    public String npc = "Brandt";
    /** Wo abgeholt wird („hol sie im Materiallager ab“). */
    public String place = "im Materiallager";

    /** Gebühr in Zehnteln nach diesen Einstellungen (siehe {@link de.twogg.markt.core.Werkstatt#fee}). */
    public long fee(String itemId, int damage, int maxDamage, boolean enchanted) {
        double b = de.twogg.markt.core.Werkstatt.base(de.twogg.markt.core.Werkstatt.material(itemId, items), base);
        return de.twogg.markt.core.Werkstatt.fee(b, damage, maxDamage, enchanted, wearFactor, enchantedPercent);
    }

    public static java.util.Map<String, Double> defaultBase() {
        java.util.Map<String, Double> m = new java.util.LinkedHashMap<>();
        // seit 0.7.0 halb so teuer wie in 0.6.1.s1 (Holz/Stein/Leder/Gold 1, Kupfer 1,5, Eisen/Kette 2, Diamant 4, Netherit 6)
        m.put("holz", 0.5);
        m.put("stein", 0.5);
        m.put("leder", 0.5);
        m.put("gold", 0.5);
        m.put("kupfer", 0.75);
        m.put("eisen", 1.0);
        m.put("kette", 1.0);
        m.put("diamant", 2.0);
        m.put("netherit", 3.0);
        m.put(de.twogg.markt.core.Werkstatt.SONST, 1.0);
        return m;
    }

    public static java.util.Map<String, String> defaultItems() {
        java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
        m.put("minecraft:bow", "holz");
        m.put("minecraft:crossbow", "holz");
        m.put("minecraft:fishing_rod", "holz");
        m.put("minecraft:carrot_on_a_stick", "holz");
        m.put("minecraft:warped_fungus_on_a_stick", "holz");
        m.put("minecraft:shield", "holz");
        m.put("minecraft:shears", "eisen");
        m.put("minecraft:flint_and_steel", "eisen");
        m.put("minecraft:turtle_helmet", "eisen");
        m.put("minecraft:brush", "kupfer");
        m.put("minecraft:wolf_armor", "eisen");
        m.put("minecraft:trident", "diamant");
        m.put("minecraft:mace", "diamant");
        m.put("minecraft:elytra", "diamant");
        return m;
    }
}
