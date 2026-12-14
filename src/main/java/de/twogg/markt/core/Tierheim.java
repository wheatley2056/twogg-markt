package de.twogg.markt.core;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Brandts Tierheim (seit 0.6.1.s2): Spieler adoptieren bei Brandt gegen WLC ein Haustier – Katze, Hund, Papagei
 * (gezähmt), Frosch und Hase (benannt, an der Leine) oder einen Axolotl im Eimer. Höchstens {@code perWeek} Adoptionen
 * pro Woche und {@code maxPets} lebende Haustiere je Spieler. Hier nur Daten und Regeln ohne Minecraft (getestet in
 * {@code TierheimTest}); die Zeit kommt immer als Parameter {@code now} (ms) herein.
 * <p>
 * Die Woche beginnt am {@code weekStart} um {@code weekTime} in {@code zone} (Standard Montag 05:00 Europe/Berlin, wie
 * der Zeitkauf der Farmwelt). Sommer- und Winterzeit erledigt {@link Restock#lastSlot}.
 */
public final class Tierheim {
    private Tierheim() {}

    /** Entity-Tag mit dem Besitzer: {@code twogg_markt.haustier:<uuid>}. */
    public static final String OWNER_TAG = "twogg_markt.haustier:";
    /** Entity-Tag mit der Kennung in der Liste: {@code twogg_markt.tier:<id>} (für den Tod, Admin-Befehle). */
    public static final String PET_TAG = "twogg_markt.tier:";
    /** Schlüssel in den Eimer-Daten eines Axolotls (damit Besitzer und Kennung das Auskippen überstehen). */
    public static final String BUCKET_KEY = "twogg_markt_haustier";
    public static final int MAX_NAME = 24;

    /** Grammatik: „Eine Katze … pass auf sie auf“, „Ein Hund … pass auf ihn auf“. */
    public enum Genus {
        F("Eine", "sie", "Sie"), M("Ein", "ihn", "Er");

        public final String article;
        public final String accusative;
        public final String nominative;

        Genus(String article, String accusative, String nominative) {
            this.article = article;
            this.accusative = accusative;
            this.nominative = nominative;
        }
    }

    /** Aussehen: Schlüssel im Befehl, deutscher Name, Kennung in Minecraft (Registry-Pfad bzw. Enum-Name). */
    public record Variante(String key, String label, String mc) {}

    /** Die Tierarten. {@code key} = Schlüssel in der Config ({@code tierheim.arten}) und in den Befehlen. */
    public enum Art {
        KATZE("katze", "Katze", Genus.F, "Fell", true, List.of(
                new Variante("schwarz", "schwarz", "all_black"),
                new Variante("schwarzweiss", "schwarz-weiß", "black"),
                new Variante("weiss", "weiß", "white"),
                new Variante("getigert", "getigert", "tabby"),
                new Variante("rot", "rot getigert", "red"),
                new Variante("dreifarbig", "dreifarbig", "calico"),
                new Variante("siam", "Siam", "siamese"),
                new Variante("kurzhaar", "Britisch Kurzhaar", "british_shorthair"),
                new Variante("perser", "Perser", "persian"),
                new Variante("ragdoll", "Ragdoll", "ragdoll"),
                new Variante("jellie", "Jellie", "jellie"))),
        HUND("hund", "Hund", Genus.M, "Fell", true, List.of(
                new Variante("hell", "hell", "pale"),
                new Variante("gefleckt", "gefleckt", "spotted"),
                new Variante("schnee", "schneeweiß", "snowy"),
                new Variante("schwarz", "schwarz", "black"),
                new Variante("asche", "aschgrau", "ashen"),
                new Variante("rost", "rostrot", "rusty"),
                new Variante("wald", "waldbraun", "woods"),
                new Variante("kastanie", "kastanienbraun", "chestnut"),
                new Variante("gestreift", "gestreift", "striped"))),
        PAPAGEI("papagei", "Papagei", Genus.M, "Gefieder", true, List.of(
                new Variante("rot", "rot", "red_blue"),
                new Variante("blau", "blau", "blue"),
                new Variante("gruen", "grün", "green"),
                new Variante("hellblau", "hellblau", "yellow_blue"),
                new Variante("grau", "grau", "gray"))),
        AXOLOTL("axolotl", "Axolotl", Genus.M, "Farbe", false, List.of(
                new Variante("rosa", "rosa", "lucy"),
                new Variante("braun", "braun", "wild"),
                new Variante("gold", "gold", "gold"),
                new Variante("tuerkis", "türkis", "cyan"),
                new Variante("blau", "blau", "blue"))),
        FROSCH("frosch", "Frosch", Genus.M, "Farbe", false, List.of(
                new Variante("gemaessigt", "orange, gemäßigt", "temperate"),
                new Variante("warm", "weiß, warm", "warm"),
                new Variante("kalt", "grün, kalt", "cold"))),
        HASE("hase", "Hase", Genus.M, "Fell", false, List.of(
                new Variante("braun", "braun", "brown"),
                new Variante("weiss", "weiß", "white"),
                new Variante("schwarz", "schwarz", "black"),
                new Variante("gefleckt", "weiß gefleckt", "white_splotched"),
                new Variante("gold", "goldgelb", "gold"),
                new Variante("salzpfeffer", "Salz und Pfeffer", "salt")));

        public final String key;
        public final String label;
        public final Genus genus;
        /** „Fell“, „Gefieder“, „Farbe“ – für „Welches Fell soll sie haben?“. */
        public final String look;
        /** Gezähmt (folgt, sitzt) – Katze, Hund, Papagei. */
        public final boolean tamable;
        public final List<Variante> varianten;

        Art(String key, String label, Genus genus, String look, boolean tamable, List<Variante> varianten) {
            this.key = key;
            this.label = label;
            this.genus = genus;
            this.look = look;
            this.tamable = tamable;
            this.varianten = varianten;
        }

        /** Frosch und Hase laufen an der Leine mit. */
        public boolean leashed() {
            return this == FROSCH || this == HASE;
        }

        /** Der Axolotl kommt im Eimer (an Land trocknet er aus). */
        public boolean bucket() {
            return this == AXOLOTL;
        }

        public Variante variante(String key) {
            if (key == null) return null;
            String k = key.trim().toLowerCase(Locale.ROOT);
            for (Variante v : varianten) if (v.key.equals(k)) return v;
            return null;
        }

        /** Variante zur Minecraft-Kennung (für Anzeigen aus vorhandenen Tieren). */
        public Variante byMc(String mc) {
            for (Variante v : varianten) if (v.mc.equals(mc)) return v;
            return null;
        }

        public static Art of(String key) {
            if (key == null) return null;
            String k = key.trim().toLowerCase(Locale.ROOT);
            for (Art a : values()) if (a.key.equals(k)) return a;
            return null;
        }
    }

    // ------------------------------------------------------------------ Buchführung

    /** Tierheim-Konto eines Spielers in den Weltdaten ({@code tierheim} → UUID). */
    public static final class Halter {
        /** Letzter bekannter Spielername. */
        public String name = "";
        /** Woche der letzten Adoption ({@link #weekKey}), "" = noch nie oder zurückgesetzt. */
        public String week = "";
        /** Adoptionen in {@link #week}. */
        public int count;
        /** Adoptionen insgesamt (nur zur Anzeige). */
        public int total;
        /** Lebende Haustiere (gestorbene werden gestrichen). */
        public List<Tier> tiere = new ArrayList<>();

        public int adoptedIn(String currentWeek) {
            return currentWeek != null && currentWeek.equals(week) ? count : 0;
        }

        public void add(String currentWeek, Tier t) {
            if (!currentWeek.equals(week)) {
                week = currentWeek;
                count = 0;
            }
            count++;
            total++;
            tiere.add(t);
        }

        /** Admin: Wochenlimit zurücksetzen. @return ob es etwas zurückzusetzen gab */
        public boolean resetWeek() {
            boolean had = count > 0;
            week = "";
            count = 0;
            return had;
        }

        public Tier tier(String id) {
            for (Tier t : tiere) if (t.id.equals(id)) return t;
            return null;
        }

        /** Tier nach Kennung ({@code t3}) oder Name (ohne Groß-/Kleinschreibung). */
        public Tier find(String idOrName) {
            if (idOrName == null) return null;
            Tier t = tier(idOrName);
            if (t != null) return t;
            for (Tier x : tiere) if (x.name.equalsIgnoreCase(idOrName.trim())) return x;
            return null;
        }

        public boolean empty() {
            return tiere.isEmpty() && count <= 0 && total <= 0;
        }
    }

    /** Ein adoptiertes Haustier. */
    public static final class Tier {
        /** Kennung, z. B. {@code t12} (steht auch als Entity-Tag am Tier). */
        public String id = "";
        /** {@link Art#key}. */
        public String art = "";
        /** {@link Variante#key}. */
        public String variante = "";
        public String name = "";
        /** UUID des Tiers; "" beim Axolotl im Eimer. */
        public String entity = "";
        /** Adoptiert am (ms). */
        public long adopted;
        /** Gezahlt in Zehnteln. */
        public long price;

        public Tier() {}

        public Tier(String id, Art art, Variante v, String name, String entity, long adopted, long price) {
            this.id = id;
            this.art = art.key;
            this.variante = v.key;
            this.name = name;
            this.entity = entity == null ? "" : entity;
            this.adopted = adopted;
            this.price = price;
        }

        /** „Katze, schwarz“. */
        public String describe() {
            Art a = Art.of(art);
            if (a == null) return art;
            Variante v = a.variante(variante);
            return a.label + (v == null ? "" : ", " + v.label);
        }
    }

    // ------------------------------------------------------------------ Regeln

    /** Warum keine Adoption geht: Wochenlimit, zu viele Haustiere – sonst {@code null}. */
    public enum Block { WEEK, FULL }

    public static Block blocker(Halter h, String currentWeek, int perWeek, int maxPets) {
        if (h != null && h.tiere.size() >= Math.max(1, maxPets)) return Block.FULL;
        if (h != null && h.adoptedIn(currentWeek) >= Math.max(1, perWeek)) return Block.WEEK;
        return null;
    }

    /** Adoptionen, die diese Woche noch frei sind. */
    public static int left(Halter h, String currentWeek, int perWeek) {
        return Math.max(0, Math.max(1, perWeek) - (h == null ? 0 : h.adoptedIn(currentWeek)));
    }

    /** Preis in Zehnteln (auf 0,1 gerundet, nie negativ). */
    public static long tenths(double coins) {
        if (!Double.isFinite(coins) || coins <= 0) return 0;
        return Math.round(coins * 10 + 1e-9);
    }

    // ------------------------------------------------------------------ Woche

    /** {@code "montag"}, {@code "Mo"}, {@code "monday"} … → Wochentag; Unbekanntes → Montag. */
    public static DayOfWeek parseDay(String s) {
        String v = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        return switch (v) {
            case "dienstag", "di", "tuesday", "tue" -> DayOfWeek.TUESDAY;
            case "mittwoch", "mi", "wednesday", "wed" -> DayOfWeek.WEDNESDAY;
            case "donnerstag", "do", "thursday", "thu" -> DayOfWeek.THURSDAY;
            case "freitag", "fr", "friday", "fri" -> DayOfWeek.FRIDAY;
            case "samstag", "sonnabend", "sa", "saturday", "sat" -> DayOfWeek.SATURDAY;
            case "sonntag", "so", "sunday", "sun" -> DayOfWeek.SUNDAY;
            default -> DayOfWeek.MONDAY;
        };
    }

    public static String germanDay(DayOfWeek d) {
        return switch (d) {
            case MONDAY -> "Montag";
            case TUESDAY -> "Dienstag";
            case WEDNESDAY -> "Mittwoch";
            case THURSDAY -> "Donnerstag";
            case FRIDAY -> "Freitag";
            case SATURDAY -> "Samstag";
            case SUNDAY -> "Sonntag";
        };
    }

    /**
     * Schlüssel der Woche, zu der {@code now} gehört: Datum ihres Beginns, z. B. {@code "2026-11-30"} (Montag 05:00).
     * Montag 03:00 gehört noch zur alten Woche.
     */
    public static String weekKey(long now, DayOfWeek start, LocalTime time, ZoneId zone) {
        return Instant.ofEpochMilli(Restock.lastSlot(now, start, time, zone)).atZone(zone).toLocalDate().toString();
    }

    /** Beginn der nächsten Woche (ms). */
    public static long nextWeek(long now, DayOfWeek start, LocalTime time, ZoneId zone) {
        return Restock.nextSlot(now, start, time, zone);
    }

    /** „Montag, 7.12., 05:00 Uhr“. */
    public static String when(long at, ZoneId zone) {
        ZonedDateTime z = Instant.ofEpochMilli(at).atZone(zone);
        return germanDay(z.getDayOfWeek()) + ", " + z.getDayOfMonth() + "." + z.getMonthValue() + "., "
                + String.format(Locale.ROOT, "%02d:%02d", z.getHour(), z.getMinute()) + " Uhr";
    }

    // ------------------------------------------------------------------ Name

    /** Name ohne Ränder, mehrfache Leerzeichen zusammengezogen ({@code null} → ""). Steuerzeichen bleiben (→ abgelehnt). */
    public static String cleanName(String raw) {
        return raw == null ? "" : raw.strip().replaceAll(" {2,}", " ");
    }

    /**
     * Warum der Name nicht geht, sonst {@code null}: nicht leer, höchstens {@link #MAX_NAME} Zeichen, nur Buchstaben,
     * Ziffern, Leerzeichen, Bindestrich und Apostroph – also keine Formatcodes (§), keine Steuerzeichen.
     */
    public static String nameProblem(String raw) {
        String n = cleanName(raw);
        if (n.isEmpty()) return "Wie soll es denn heißen? Der Name darf nicht leer sein.";
        if (n.codePointCount(0, n.length()) > MAX_NAME) return "Der Name ist zu lang – höchstens " + MAX_NAME + " Zeichen.";
        if (n.indexOf('§') >= 0) return "Bitte ohne Formatcodes (§).";
        for (int i = 0; i < n.length(); ) {
            int cp = n.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT) return "Der Name enthält unsichtbare Zeichen.";
            if (!(Character.isLetterOrDigit(cp) || cp == ' ' || cp == '-' || cp == '\'')) {
                return "Im Namen gehen nur Buchstaben, Ziffern, Leerzeichen, - und '.";
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Angebot (Einmal-Schlüssel)

    /**
     * Offener Schritt einer Adoption: Schlüssel, Ablauf, Ort (wo der Spieler Brandt angesprochen hat), gewähltes Tier und
     * – nach der Namenseingabe – der Name. Jeder Schritt bekommt einen neuen Schlüssel; Kaufen verbraucht ihn.
     */
    public record Offer(String token, long expiresMillis, String dimension, double x, double y, double z,
                        Art art, Variante variante, String name) {
        public Offer withName(String token, long expiresMillis, String newName) {
            return new Offer(token, expiresMillis, dimension, x, y, z, art, variante, newName);
        }
    }

    /** Antwort von {@link #offerProblem}. */
    public enum OfferProblem { INVALID, EXPIRED, FAR }

    /**
     * Warum der Klick nicht gilt, oder {@code null}. Prüft Schlüssel, Ablauf und – wenn {@code maxDistance > 0} – dass
     * der Spieler noch in derselben Dimension höchstens {@code maxDistance} Blöcke vom Ort des Angebots steht.
     */
    public static OfferProblem offerProblem(Offer offer, String token, long nowMillis, String dimension, double x, double y, double z, int maxDistance) {
        if (offer == null || token == null || !offer.token().equals(token)) return OfferProblem.INVALID;
        if (nowMillis > offer.expiresMillis()) return OfferProblem.EXPIRED;
        if (maxDistance > 0) {
            if (!offer.dimension().equals(dimension)) return OfferProblem.FAR;
            double dx = x - offer.x(), dy = y - offer.y(), dz = z - offer.z();
            if (dx * dx + dy * dy + dz * dz > (double) maxDistance * maxDistance) return OfferProblem.FAR;
        }
        return null;
    }

    /** Ergebnis von {@link OfferBook#use}: gültiges Angebot oder der Grund. */
    public record Use(Offer offer, OfferProblem problem) {}

    /**
     * Offene Schritte je Spieler (höchstens einer). Ein abgelaufener oder zu weit entfernter Schritt verfällt beim
     * nächsten Klick; {@code consume} (Kaufen) verbraucht den Schlüssel auch bei Erfolg – ein zweiter Klick auf denselben
     * Knopf gilt nicht mehr. Ein falscher Schlüssel lässt den offenen Schritt stehen.
     */
    public static final class OfferBook {
        private final Map<String, Offer> offers = new HashMap<>();

        public void put(String player, Offer o) {
            offers.put(player, o);
        }

        public Offer get(String player) {
            return offers.get(player);
        }

        public void remove(String player) {
            offers.remove(player);
        }

        public Use use(String player, String token, long now, String dimension, double x, double y, double z, int maxDistance, boolean consume) {
            Offer o = offers.get(player);
            OfferProblem p = offerProblem(o, token, now, dimension, x, y, z, maxDistance);
            if (p == OfferProblem.INVALID) return new Use(null, p);
            if (p != null || consume) offers.remove(player);
            return new Use(p == null ? o : null, p);
        }
    }

    // ------------------------------------------------------------------ Besitzer am Tier

    /** Besitzer aus den Entity-Tags ({@code null} = kein Haustier aus dem Tierheim). */
    public static String ownerFromTags(Iterable<String> tags) {
        for (String t : tags) if (t.startsWith(OWNER_TAG)) return t.substring(OWNER_TAG.length());
        return null;
    }

    /** Kennung aus den Entity-Tags oder {@code null}. */
    public static String petFromTags(Iterable<String> tags) {
        for (String t : tags) if (t.startsWith(PET_TAG)) return t.substring(PET_TAG.length());
        return null;
    }
}
