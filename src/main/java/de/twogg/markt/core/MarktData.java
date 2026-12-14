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

/** Weltdaten des Markts ({@code <welt>/twogg-markt/markt.json}). */
public final class MarktData {
    /** Stand der Weltdaten: 1 bis 0.5.2, 2 seit 0.6.0 (siehe {@link #migrate}). */
    public static final int VERSION = 2;
    public int version = 1;
    public Map<String, Plot> plots = new LinkedHashMap<>();
    /** Server-Läden: ID → Laden. */
    public Map<String, Laden> laeden = new LinkedHashMap<>();
    /** Räumdienst-Zonen: ID → Bereich. */
    public Map<String, Zone> zones = new LinkedHashMap<>();
    public List<Job> jobs = new ArrayList<>();
    public long lastJobRefresh;
    public int nextJob = 1;

    /** Ankauf: verkaufte Bündel pro Item, klingt mit der Zeit ab (siehe {@link MarketMath#decay}). */
    public Map<String, Double> sold = new HashMap<>();
    public long soldUpdated;

    /** Tageszähler pro Spieler (Ankauf je Item, Schnee). Werden bei Tageswechsel geleert. */
    public String day = "";
    public Map<String, Daily> daily = new HashMap<>();

    /** Offene Auszahlungen pro Spieler (Kasse bei Ablauf, Erstattungen): werden beim nächsten Login gezahlt. */
    public Map<String, Pending> pending = new HashMap<>();
    /** Abholfach: gelieferte Ware für Spieleraufträge, als serialisierte Stapel. */
    public Map<String, List<JsonElement>> pickup = new HashMap<>();

    /** Weihnachtsmarkt-Event. */
    public MarktEvent event = new MarktEvent();
    /** Marktgelände (Musik, Atmosphäre); null = ganzer Server. */
    public Box area;
    /** Bestenliste-Tafel: Ort und Hologramm. */
    public Box leaderboard;
    public String leaderboardHolo = "";
    /** Adventskalender: Jahr und geöffnete Türchen pro Spieler. */
    public int adventYear;
    public Map<String, List<Integer>> advent = new HashMap<>();
    /** Spieler (UUID), die das Markt-Handbuch schon bekommen haben. */
    public Set<String> guideGiven = new HashSet<>();
    /** Brandts Werkstatt: Konto je Spieler (UUID) mit Aufträgen und Werkstattmarken. */
    public Map<String, Werkstatt.Kunde> werkstatt = new LinkedHashMap<>();
    public int nextRepair = 1;
    /** Brandts Tierheim: Konto je Spieler (UUID) mit Wochenlimit und lebenden Haustieren. */
    public Map<String, Tierheim.Halter> tierheim = new LinkedHashMap<>();
    public int nextPet = 1;

    public static final class Zone {
        public String id = "";
        public String name = "";
        public Box box = new Box();
    }

    public static final class Daily {
        public Map<String, Integer> bought = new HashMap<>();
        public int snowBlocks;
        public long snowPaid;
    }

    public static final class Pending {
        public long amount;
        public String name = "";
        public List<String> reasons = new ArrayList<>();
    }

    public void sanitize() {
        if (plots == null) plots = new LinkedHashMap<>();
        if (laeden == null) laeden = new LinkedHashMap<>();
        sanitizeLaeden();
        if (zones == null) zones = new LinkedHashMap<>();
        if (jobs == null) jobs = new ArrayList<>();
        if (sold == null) sold = new HashMap<>();
        if (daily == null) daily = new HashMap<>();
        if (pending == null) pending = new HashMap<>();
        if (pickup == null) pickup = new HashMap<>();
        if (day == null) day = "";
        if (event == null) event = new MarktEvent();
        event.sanitize();
        if (advent == null) advent = new HashMap<>();
        if (guideGiven == null) guideGiven = new HashSet<>();
        if (leaderboardHolo == null) leaderboardHolo = "";
        sanitizeWerkstatt();
        sanitizeTierheim();
        sanitizePlots();
        zones.values().removeIf(z -> z == null || z.box == null);
        sanitizeJobs();
    }

    /** Läden: Listen anlegen, Ankauf-Faktoren begrenzen. */
    private void sanitizeLaeden() {
        for (Laden l : laeden.values()) {
            if (l.sells == null) l.sells = new ArrayList<>();
            if (l.buys == null) l.buys = new ArrayList<>();
            if (l.waren == null) l.waren = new ArrayList<>();
            // NaN/unendlich aus Hand-Edits ließe das Speichern scheitern; Ankauf höchstens 0,95 × Preis
            l.spread = Double.isFinite(l.spread) ? StockMath.spread(l.spread) : 0.6;
            l.waren.removeIf(Objects::isNull);
            for (Laden.Ware w : l.waren) w.spread = MarktConfigCheck.wareSpread(w.spread);
        }
    }

    /** Werkstatt: Kunden und Aufträge vervollständigen, Aufträge ohne Stapel entfernen. */
    private void sanitizeWerkstatt() {
        if (werkstatt == null) werkstatt = new LinkedHashMap<>();
        werkstatt.values().removeIf(Objects::isNull);
        for (Werkstatt.Kunde k : werkstatt.values()) {
            if (k.name == null) k.name = "";
            if (k.markenKeys == null) k.markenKeys = new ArrayList<>();
            if (k.auftraege == null) k.auftraege = new ArrayList<>();
            k.marken = Math.max(0, k.marken);
            k.markenNeu = Math.max(0, k.markenNeu);
            // Aufträge ohne Stapel gibt es nicht (nichts zum Zurückgeben); alles andere bleibt, auch wenn das Item fehlt
            k.auftraege.removeIf(a -> a == null || a.item == null || a.item.isJsonNull());
            for (Werkstatt.Auftrag a : k.auftraege) {
                if (a.id == null || a.id.isBlank()) a.id = "r" + (nextRepair++);
                if (a.itemId == null) a.itemId = "";
                if (a.material == null) a.material = Werkstatt.SONST;
            }
        }
        nextRepair = Math.max(1, nextRepair);
    }

    /** Tierheim: Halter und Tiere vervollständigen, unbekannte Arten entfernen. */
    private void sanitizeTierheim() {
        if (tierheim == null) tierheim = new LinkedHashMap<>();
        tierheim.values().removeIf(Objects::isNull);
        nextPet = Math.max(1, nextPet);
        for (Tierheim.Halter h : tierheim.values()) {
            if (h.name == null) h.name = "";
            if (h.week == null) h.week = "";
            h.count = Math.max(0, h.count);
            h.total = Math.max(0, h.total);
            if (h.tiere == null) h.tiere = new ArrayList<>();
            h.tiere.removeIf(t -> t == null || Tierheim.Art.of(t.art) == null);
            for (Tierheim.Tier t : h.tiere) {
                if (t.id == null || t.id.isBlank()) t.id = "t" + (nextPet++);
                if (t.variante == null) t.variante = "";
                if (t.name == null) t.name = "";
                if (t.entity == null) t.entity = "";
            }
        }
    }

    /** Stände: ID aus dem Schlüssel, fehlende Felder, Preise nicht negativ. */
    private void sanitizePlots() {
        plots.values().removeIf(p -> p == null || p.box == null);
        for (Map.Entry<String, Plot> e : plots.entrySet()) {
            Plot p = e.getValue();
            p.id = e.getKey();
            if (p.name == null || p.name.isBlank()) p.name = p.id;
            if (p.note == null) p.note = "";
            if (p.mode == null) p.mode = Plot.Mode.BOTH;
            if (p.owner == null) p.owner = "";
            if (p.ownerName == null) p.ownerName = "";
            if (p.helpers == null) p.helpers = new LinkedHashMap<>();
            if (p.offers == null) p.offers = new ArrayList<>();
            p.offers.removeIf(o -> o == null || o.item == null);
            if (p.hologram == null) p.hologram = "";
            p.maxPeriods = Math.max(1, p.maxPeriods);
            p.rentPrice = Math.max(0, p.rentPrice);
            p.buyPrice = Math.max(0, p.buyPrice);
        }
    }

    /** Aufträge ohne Item entfernen, fehlende Felder füllen. */
    private void sanitizeJobs() {
        jobs.removeIf(j -> j == null || j.item == null || j.item.isBlank());
        for (Job j : jobs) {
            if (j.doneBy == null) j.doneBy = new ArrayList<>();
            if (j.poster == null) j.poster = "";
            if (j.posterName == null) j.posterName = "";
            if (j.title == null) j.title = "";
        }
    }

    /**
     * Weltdaten von vor 0.6.0 hochziehen (einmal): Beispielaufträge der alten Vorlage vom Brett nehmen (nur
     * Marktaufträge, deren Titel und Item aus der Vorlage stammen – Spieleraufträge bleiben) und in Brandts Lager die
     * Zeilen mit unbegrenztem Vorrat (feste Verkäufe) und festem Ankauf entfernen; dort gelten nur noch Waren mit
     * Bestand aus {@code lager.items}.
     *
     * @return Meldungen fürs Log; leer = nichts zu tun
     */
    public List<String> migrate(MarktConfig cfg) {
        List<String> out = new ArrayList<>();
        if (version >= VERSION) return out;
        int before = jobs.size();
        jobs.removeIf(j -> j.system && (j.poster == null || j.poster.isBlank()) && MarktDefaults.isSampleJob(j.title, j.item));
        if (jobs.size() < before) out.add((before - jobs.size()) + " Beispielaufträge vom Auftragsbrett entfernt (Spieleraufträge bleiben).");
        LagerConfig lc = cfg == null ? null : cfg.lager;
        Laden l = lc == null || !lc.enabled ? null : laeden.get(lc.laden);
        if (l != null && (!l.sells.isEmpty() || !l.buys.isEmpty())) {
            out.add("Brandts Lager „" + l.id + "“: " + l.sells.size() + " Verkaufszeilen mit unbegrenztem Vorrat und " + l.buys.size()
                    + " feste Ankaufszeilen entfernt (Kopie: markt.json.vor-0.6.0).");
            l.sells.clear();
            l.buys.clear();
        }
        out.add("Weltdaten von Version " + version + " auf " + VERSION + " gebracht.");
        version = VERSION;
        return out;
    }

    public Plot plotAt(String dim, int x, int y, int z) {
        for (Plot p : plots.values()) if (p.box.contains(dim, x, y, z)) return p;
        return null;
    }

    public Zone zoneAt(String dim, int x, int y, int z) {
        for (Zone zn : zones.values()) if (zn.box.contains(dim, x, y, z)) return zn;
        return null;
    }

    /** Tageszähler zum Ändern (legt die Zeile an). */
    public Daily daily(String uuid) {
        return daily.computeIfAbsent(uuid, k -> new Daily());
    }

    /** Tageszähler nur zum Lesen (Ansichten): legt nichts an, ohne Eintrag eine leere Zeile. */
    public Daily dailyOrEmpty(String uuid) {
        Daily d = daily.get(uuid);
        return d != null ? d : new Daily();
    }

    /** Weltdaten für eine neue Welt oder nach einer unlesbaren Datei: aktueller Stand, nichts umzustellen. */
    public static MarktData fresh() {
        MarktData d = new MarktData();
        d.version = VERSION;
        return d;
    }

    public void addPending(String uuid, String name, long amount, String reason) {
        if (amount <= 0) return;
        Pending p = pending.computeIfAbsent(uuid, k -> new Pending());
        p.amount += amount;
        if (name != null && !name.isBlank()) p.name = name;
        if (p.reasons.size() < 20) p.reasons.add(reason);
    }

    public Job job(String id) {
        for (Job j : jobs) if (j.id.equals(id)) return j;
        return null;
    }
}
