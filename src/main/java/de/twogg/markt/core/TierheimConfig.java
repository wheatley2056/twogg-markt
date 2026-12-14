package de.twogg.markt.core;

/**
 * Brandts Tierheim. Bedienung über Chat ({@code /tierheim}) und {@code markt tierheim oeffnen {player}} für den
 * Storyteller-NPC – kein Client-Update nötig.
 */
public final class TierheimConfig {
    public boolean enabled = true;
    /**
     * Adoptieren nur bei Brandt: nachdem der NPC {@code markt tierheim oeffnen {player}} ausgeführt hat und
     * höchstens 8 Blöcke davon entfernt. {@code false} = überall per {@code /tierheim}.
     */
    public boolean onlyAtNpc = true;
    /** Adoptionen je Spieler und Woche (1 … 7). */
    public int perWeek = 1;
    /** Höchstens so viele lebende Haustiere je Spieler (1 … 20); gestorbene zählen nicht. */
    public int maxPets = 3;
    /** Die Woche beginnt an diesem Tag ({@code montag} … {@code sonntag}) um {@link #weekTime} in {@link #zone}. */
    public String weekStart = "montag";
    public String weekTime = "05:00";
    public String zone = "Europe/Berlin";
    /** So lange (Sekunden) gelten die Knöpfe eines Schritts (Aussehen, Name, Kaufen), 30 … 1800. */
    public int offerSeconds = 120;
    /** Name des NPC in den Meldungen. */
    public String npc = "Brandt";
    /** Tierarten: {@code katze}, {@code hund}, {@code papagei}, {@code axolotl}, {@code frosch}, {@code hase}. */
    public java.util.Map<String, TierArt> arten = defaultArten();

    public static java.util.Map<String, TierArt> defaultArten() {
        java.util.Map<String, TierArt> m = new java.util.LinkedHashMap<>();
        for (de.twogg.markt.core.Tierheim.Art a : de.twogg.markt.core.Tierheim.Art.values()) m.put(a.key, new TierArt(defaultPrice(a), a.label));
        return m;
    }

    /** Katze 20, Hund 30, Papagei 20, Axolotl 20, Frosch 15, Hase 15 WLC. */
    public static double defaultPrice(de.twogg.markt.core.Tierheim.Art a) {
        return switch (a) {
            case HUND -> 30.0;
            case FROSCH, HASE -> 15.0;
            default -> 20.0;
        };
    }

    /** Einstellungen der Art (nie {@code null}, nach {@link MarktConfigCheck#sanitize}). */
    public TierArt art(de.twogg.markt.core.Tierheim.Art a) {
        TierArt t = arten == null ? null : arten.get(a.key);
        return t == null ? new TierArt(defaultPrice(a), a.label) : t;
    }

    /** Eine Tierart im Tierheim: anbieten ja/nein, Preis in Coins, Anzeigename. */
    public static final class TierArt {
        public boolean enabled = true;
        public double price;
        public String name = "";

        public TierArt() {}

        public TierArt(double price, String name) {
            this.price = price;
            this.name = name;
        }
    }
}
