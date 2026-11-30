package de.twogg.markt.core;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Brandts Werkstatt (seit 0.6.1.s1): Spieler geben ein beschädigtes Werkzeug, eine Waffe oder ein Rüstungsteil ab, zahlen
 * eine Gebühr (oder lösen eine Werkstattmarke ein) und holen es nach {@link MarktConfig.Werkstatt#minutes} Minuten echter
 * Zeit mit voller Haltbarkeit wieder ab. Hier nur Daten und Regeln, ohne Minecraft (getestet in {@code WerkstattTest});
 * die Zeit kommt immer als Parameter {@code now} (ms) herein.
 */
public final class Werkstatt {
    private Werkstatt() {}

    /** Material, wenn kein anderes erkannt wird. */
    public static final String SONST = "sonst";
    /** So viele Schlüssel vergebener Marken merkt sich der Markt je Spieler (gegen doppelte Vergabe). */
    public static final int KEYS = 40;

    /** Werkstatt-Konto eines Spielers in den Weltdaten ({@code werkstatt} → UUID). */
    public static final class Kunde {
        /** Letzter bekannter Spielername (für Admin-Listen und Befehle mit Namen). */
        public String name = "";
        /** Werkstattmarken: jede macht einen Auftrag gratis. */
        public int marken;
        /** Marken, die gutgeschrieben wurden, während der Spieler offline war (Meldung beim nächsten Login). */
        public int markenNeu;
        /** Schlüssel der zuletzt vergebenen Marken (z. B. {@code icebreaker:2026-11-29}), höchstens {@link #KEYS}. */
        public List<String> markenKeys = new ArrayList<>();
        /** Offene Aufträge (in der Werkstatt oder fertig zum Abholen). */
        public List<Auftrag> auftraege = new ArrayList<>();

        /**
         * Marke gutschreiben. Ein Schlüssel zählt nur einmal ({@code null}/leer = ohne Prüfung).
         *
         * @return {@code false}, wenn der Schlüssel schon vergeben war (dann ändert sich nichts)
         */
        public boolean grant(String key) {
            if (key != null && !key.isBlank()) {
                if (markenKeys.contains(key)) return false;
                markenKeys.add(key);
                while (markenKeys.size() > KEYS) markenKeys.removeFirst();
            }
            marken++;
            return true;
        }

        /** Eine Marke einlösen. @return {@code false} ohne Marke */
        public boolean useMarke() {
            if (marken <= 0) return false;
            marken--;
            return true;
        }

        public boolean empty() {
            return marken <= 0 && markenNeu <= 0 && auftraege.isEmpty() && markenKeys.isEmpty();
        }
    }

    /** Ein Werkstatt-Auftrag. Der Stapel liegt so, wie er abgegeben wurde (beschädigt); repariert wird beim Abholen. */
    public static final class Auftrag {
        public String id = "";
        /** Kompletter Stapel (ItemStack-JSON mit allen Datenkomponenten) wie abgegeben. */
        public JsonElement item;
        /** Item-ID zur Anzeige und fürs Log. */
        public String itemId = "";
        public String material = SONST;
        public int damage;
        public int maxDamage;
        /** Gezahlte Gebühr in Zehnteln (0 mit Marke). */
        public long fee;
        /** Bar bezahlt (Erstattung dann trotzdem aufs Konto). */
        public boolean cash;
        /** Mit Werkstattmarke bezahlt. */
        public boolean marke;
        public long created;
        /** Fertig ab (ms). */
        public long readyAt;
        /** Fertigmeldung verschickt. */
        public boolean notified;
        /** Von der Marktleitung zurückgegeben: unrepariert, Gebühr bzw. Marke erstattet. */
        public boolean returned;

        public boolean ready(long now) {
            return now >= readyAt;
        }

        public long remaining(long now) {
            return Math.max(0, readyAt - now);
        }

        /** Abnutzung in Prozent (0–100, gerundet). */
        public int wearPercent() {
            return Werkstatt.wearPercent(damage, maxDamage);
        }
    }

    // ------------------------------------------------------------------ Regeln

    /** Darf das Teil in die Werkstatt? Nur mit Haltbarkeit und beschädigt. */
    public static boolean repairable(int damage, int maxDamage) {
        return maxDamage > 0 && damage > 0;
    }

    /** Abnutzung 0…1. */
    public static double wear(int damage, int maxDamage) {
        if (maxDamage <= 0) return 0;
        return Math.max(0, Math.min(1, (double) damage / maxDamage));
    }

    public static int wearPercent(int damage, int maxDamage) {
        return (int) Math.round(wear(damage, maxDamage) * 100);
    }

    /**
     * Material eines Items: zuerst die eigene Zuordnung {@code items} (Item-ID → Material), dann am Namen
     * ({@code wooden_}, {@code stone_}, {@code leather_}, {@code golden_}, {@code copper_}, {@code iron_},
     * {@code chainmail_}, {@code diamond_}, {@code netherite_}), sonst {@link #SONST}.
     */
    public static String material(String itemId, Map<String, String> items) {
        String id = itemId == null ? "" : itemId.trim().toLowerCase(Locale.ROOT);
        if (items != null) {
            String own = items.get(id);
            if (own != null && !own.isBlank()) return own;
        }
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        if (path.startsWith("wooden_")) return "holz";
        if (path.startsWith("stone_")) return "stein";
        if (path.startsWith("leather_")) return "leder";
        if (path.startsWith("golden_")) return "gold";
        if (path.startsWith("copper_")) return "kupfer";
        if (path.startsWith("iron_")) return "eisen";
        if (path.startsWith("chainmail_")) return "kette";
        if (path.startsWith("diamond_")) return "diamant";
        if (path.startsWith("netherite_")) return "netherit";
        return SONST;
    }

    /** Grundgebühr eines Materials in Coins: Eintrag in {@code base}, sonst {@code base.sonst}, sonst 1 (seit 0.7.0, vorher 2). */
    public static double base(String material, Map<String, Double> base) {
        Double v = base == null ? null : base.get(material);
        if (v == null && base != null) v = base.get(SONST);
        return v == null || !Double.isFinite(v) ? 1.0 : Math.max(0, v);
    }

    /**
     * Zählt ein Teil als „verzaubert“? Nur echte Verzauberungen (seit 0.7.0): Ein Teil, das nur Flüche trägt (Fluch des
     * Verschwindens, Fluch der Bindung), ist es nicht. {@code enchantments} = alle Verzauberungen, {@code curses} = davon Flüche.
     */
    public static boolean enchanted(int enchantments, int curses) {
        return enchantments > Math.max(0, curses);
    }

    /**
     * Gebühr in Zehnteln: Grundgebühr × (1 + {@code wearFactor} × Abnutzung) – also die Grundgebühr plus bis zu
     * {@code wearFactor} × Grundgebühr anteilig nach Abnutzung –, verzaubert + {@code enchantedPercent} %, auf 0,1
     * gerundet (mindestens 0,1). Unbeschädigt: 0 (wird gar nicht angenommen).
     */
    public static long fee(double base, int damage, int maxDamage, boolean enchanted, double wearFactor, double enchantedPercent) {
        if (!repairable(damage, maxDamage)) return 0;
        double coins = Math.max(0, base) * (1 + Math.max(0, wearFactor) * wear(damage, maxDamage));
        if (enchanted) coins *= 1 + Math.max(0, enchantedPercent) / 100.0;
        // kleine Zugabe gegen Gleitkomma-Reste (3,6 soll 3,6 bleiben, nicht 3,5999…)
        return Math.max(1, Math.round(coins * 10 + 1e-9));
    }

    /** Gebühr nach den Einstellungen. */
    public static long fee(MarktConfig.Werkstatt c, String itemId, int damage, int maxDamage, boolean enchanted) {
        return fee(base(material(itemId, c.items), c.base), damage, maxDamage, enchanted, c.wearFactor, c.enchantedPercent);
    }

    /** Ist noch Platz für einen Auftrag? Fertige, nicht abgeholte zählen mit. */
    public static boolean hasRoom(Kunde k, int max) {
        return k == null || k.auftraege.size() < Math.max(1, max);
    }

    /** Fertige Aufträge, deren Meldung noch aussteht. */
    public static List<Auftrag> due(Kunde k, long now) {
        List<Auftrag> out = new ArrayList<>();
        if (k != null) for (Auftrag a : k.auftraege) if (a.ready(now) && !a.notified) out.add(a);
        return out;
    }

    /** Fertige Aufträge (zum Abholen). */
    public static List<Auftrag> ready(Kunde k, long now) {
        List<Auftrag> out = new ArrayList<>();
        if (k != null) for (Auftrag a : k.auftraege) if (a.ready(now)) out.add(a);
        return out;
    }

    /** Restzeit für Spieler: auf ganze Minuten aufgerundet, „45 Min“, „1 Std 30 Min“, „unter 1 Min“. */
    public static String remainingText(long ms) {
        if (ms <= 0) return "fertig";
        long min = (ms + 59_999) / 60_000;
        if (min <= 1 && ms < 60_000) return "unter 1 Min";
        if (min < 120) return min + " Min";
        long h = min / 60, m = min % 60;
        return h + " Std" + (m > 0 ? " " + m + " Min" : "");
    }

    /**
     * Wie Brandt über das Teil spricht: „Deine Spitzhacke ist fertig – hol sie …“. {@code possessive} „Dein“/„Deine“,
     * {@code word} Kurzname, {@code verb} „ist“/„sind“, {@code pronoun} „ihn“/„sie“/„es“. {@code word} leer = unbekannte
     * Art (dann nennt die Meldung den vollen Itemnamen).
     */
    public record Noun(String possessive, String word, String verb, String pronoun) {
        public boolean known() {
            return !word.isEmpty();
        }
    }

    private static Noun f(String w) {
        return new Noun("Deine", w, "ist", "sie");
    }

    private static Noun m(String w) {
        return new Noun("Dein", w, "ist", "ihn");
    }

    private static Noun n(String w) {
        return new Noun("Dein", w, "ist", "es");
    }

    private static Noun pl(String w) {
        return new Noun("Deine", w, "sind", "sie");
    }

    /** Kurzname mit Artikel für die Item-Art (am Ende der Item-ID). */
    public static Noun noun(String itemId) {
        String id = itemId == null ? "" : itemId.toLowerCase(Locale.ROOT);
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        if (path.endsWith("_pickaxe")) return f("Spitzhacke");
        if (path.endsWith("_axe")) return f("Axt");
        if (path.endsWith("_shovel")) return f("Schaufel");
        if (path.endsWith("_hoe")) return f("Hacke");
        if (path.endsWith("_sword")) return n("Schwert");
        if (path.endsWith("_spear")) return m("Speer");
        if (path.endsWith("_helmet")) return m("Helm");
        if (path.endsWith("_chestplate")) return m("Brustpanzer");
        if (path.endsWith("_leggings")) return f("Hose");
        if (path.endsWith("_boots")) return pl("Stiefel");
        if (path.endsWith("_horse_armor")) return f("Rossharnisch");
        return switch (path) {
            case "bow" -> m("Bogen");
            case "crossbow" -> f("Armbrust");
            case "trident" -> m("Dreizack");
            case "mace" -> m("Streitkolben");
            case "shield" -> m("Schild");
            case "elytra" -> pl("Elytren");
            case "fishing_rod" -> f("Angel");
            case "shears" -> f("Schere");
            case "flint_and_steel" -> n("Feuerzeug");
            case "brush" -> m("Pinsel");
            case "carrot_on_a_stick" -> f("Karottenrute");
            case "warped_fungus_on_a_stick" -> f("Wirrpilzrute");
            case "wolf_armor" -> m("Wolfspanzer");
            default -> new Noun("Dein", "", "ist", "es");
        };
    }
}
