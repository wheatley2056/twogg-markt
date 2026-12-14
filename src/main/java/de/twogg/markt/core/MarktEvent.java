package de.twogg.markt.core;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Zustand des Weihnachtsmarkt-Events (Teil der Weltdaten). Zeiten in ms, Beträge in Zehntel-Coins. */
public final class MarktEvent {
    public enum Phase { CLOSED, OPENING, OPEN, FINALE }

    public Phase phase = Phase.CLOSED;
    public int round;
    public long startedAt;
    public long endsAt;
    /** Ende der Eröffnungs- bzw. Finalphase. */
    public long phaseUntil;
    /** Fenster der Öffnungszeiten, das zuletzt gestartet (oder manuell beendet) wurde – startet nicht noch einmal. */
    public String windowKey = "";

    public Map<String, Stats> stats = new HashMap<>();
    /** Wähler → Stand-ID. */
    public Map<String, String> votes = new HashMap<>();
    public Map<String, Integer> tickets = new HashMap<>();
    public long pot;
    public List<Gift> wichtel = new ArrayList<>();
    /** „uuid@x,y,z“ gefundener Geschenke in diesem Event. */
    public List<String> giftsFound = new ArrayList<>();
    /**
     * Seit 0.7.0.s1: schon gezählte Paare je Eventtag für die Bestenliste – {@code s|Tag|Käufer|Verkäufer} (Umsatz) und
     * {@code j|Tag|Auftraggeber|Lieferant} (Spieleraufträge). Jedes Paar zählt höchstens einmal am Tag.
     */
    public Set<String> counted = new HashSet<>();
    /**
     * Seit 0.7.1.s1: für „Bester Umsatz“ schon gezählter Betrag (Zehntel) je Paar und Eventtag – {@code Tag|Käufer|Verkäufer}.
     * Höchstens {@code event.saleCapPerPair} je Paar und Tag (siehe {@link #countSale}).
     */
    public Map<String, Long> saleCounted = new HashMap<>();

    /** Aufträge zählen für die Bestenliste erst ab dieser Belohnung (Zehntel, 1 WLC, seit 0.7.0.s1). */
    public static final long MIN_JOB_REWARD = 10;

    /** Ergebnisse des letzten Events (für die Anzeige). */
    public List<String> lastResults = new ArrayList<>();
    public long lastEnded;

    public static final class Stats {
        public String name = "";
        public long sales;
        public long snow;
        public long jobs;
        public long gifts;
    }

    public static final class Gift {
        public String from = "";
        public String name = "";
        public JsonElement item;
    }

    public boolean running() {
        return phase == Phase.OPENING || phase == Phase.OPEN;
    }

    public Stats stats(String uuid, String name) {
        Stats s = stats.computeIfAbsent(uuid, k -> new Stats());
        if (name != null && !name.isBlank()) s.name = name;
        return s;
    }

    /**
     * Wie viel von diesem Verkauf zählt für „Bester Umsatz“? (seit 0.7.1.s1, vorher zählte der erste Kauf je Paar und Tag
     * voll) Käufe eines Käufers beim selben Verkäufer zählen am Eventtag zusammen höchstens bis {@code capTenths}, nie
     * beim eigenen Stand – Scheinkäufe zwischen zwei Spielern bringen so höchstens den Deckel am Tag.
     *
     * @return zählbarer Betrag in Zehnteln (0 = zählt nicht)
     */
    public long countSale(String buyer, String seller, String day, long amount, long capTenths) {
        if (amount <= 0 || capTenths <= 0) return 0;
        if (buyer == null || seller == null || buyer.isEmpty() || seller.isEmpty() || buyer.equals(seller)) return 0;
        String key = day + "|" + buyer + "|" + seller;
        // Weltdaten von 0.7.0.s1: Hat das Paar heute schon seinen (vollen) ersten Kauf gezählt, ist der Deckel erreicht
        long done = saleCounted.getOrDefault(key, counted.contains("s|" + key) ? capTenths : 0L);
        long add = Math.min(amount, Math.max(0, capTenths - done));
        if (add > 0) saleCounted.put(key, done + add);
        return add;
    }

    /**
     * Zählt dieser erledigte Auftrag für „Fleißigste Helfer“? (seit 0.7.0.s1) Nur mit Belohnung ab 1 WLC
     * ({@link #MIN_JOB_REWARD}), nie der eigene Auftrag, und bei Spieleraufträgen höchstens einer je Auftraggeber,
     * Lieferant und Eventtag. Marktaufträge ({@code poster} leer) zählen ab 1 WLC immer.
     */
    public boolean countJob(long rewardTenths, String poster, String deliverer, String day) {
        if (rewardTenths < MIN_JOB_REWARD || deliverer == null || deliverer.isEmpty()) return false;
        if (poster == null || poster.isEmpty()) return true;
        if (poster.equals(deliverer)) return false;
        return counted.add("j|" + day + "|" + poster + "|" + deliverer);
    }

    /** Neues Event: Zähler leeren. */
    public void reset() {
        stats.clear();
        counted.clear();
        saleCounted.clear();
        votes.clear();
        tickets.clear();
        pot = 0;
        wichtel.clear();
        giftsFound.clear();
    }

    /** Stimmen pro Stand. */
    public Map<String, Long> voteCount() {
        Map<String, Long> m = new LinkedHashMap<>();
        for (String plot : votes.values()) m.merge(plot, 1L, Long::sum);
        return m;
    }

    public void sanitize() {
        if (phase == null) phase = Phase.CLOSED;
        if (windowKey == null) windowKey = "";
        if (stats == null) stats = new HashMap<>();
        if (votes == null) votes = new HashMap<>();
        if (tickets == null) tickets = new HashMap<>();
        if (wichtel == null) wichtel = new ArrayList<>();
        wichtel.removeIf(g -> g == null || g.item == null || g.from == null);
        if (giftsFound == null) giftsFound = new ArrayList<>();
        if (counted == null) counted = new HashSet<>();
        if (saleCounted == null) saleCounted = new HashMap<>();
        saleCounted.values().removeIf(Objects::isNull);
        if (lastResults == null) lastResults = new ArrayList<>();
    }
}
