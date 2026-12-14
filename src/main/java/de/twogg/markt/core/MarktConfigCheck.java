package de.twogg.markt.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.twogg.markt.core.MarktConfig.AdventDay;
import de.twogg.markt.core.MarktConfig.Buyer;
import de.twogg.markt.core.MarktConfig.BuyerItem;
import de.twogg.markt.core.MarktConfig.Event;
import de.twogg.markt.core.MarktConfig.Guide;
import de.twogg.markt.core.MarktConfig.JobTemplate;
import de.twogg.markt.core.MarktConfig.Jobs;
import de.twogg.markt.core.MarktConfig.Shop;
import de.twogg.markt.core.MarktConfig.Snow;
import de.twogg.markt.core.MarktConfig.Stalls;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Einstellungen prüfen: alte Dateien hochziehen ({@link #migrate}), offensichtliche Fehler reparieren ({@link #sanitize}). */
public final class MarktConfigCheck {
    private MarktConfigCheck() {}

    /**
     * Einstellungsdatei von vor 0.6.0 hochziehen (einmal, vor {@link #sanitize}): Brandts Lager mit der Vorlage
     * anlegen, falls es fehlt, und die Beispielaufträge der alten Vorlage aus dem Pool nehmen (eigene bleiben).
     *
     * @return Meldungen fürs Log; leer = nichts zu tun
     */
    public static List<String> migrate(MarktConfig c) {
        List<String> out = new ArrayList<>();
        if (c.configVersion >= MarktConfig.VERSION) return out;
        if (c.configVersion < 2) {
            if (c.lager == null) {
                c.lager = MarktDefaults.defaultLager();
                out.add("Brandts Lager eingerichtet: " + c.lager.items.size() + " Waren mit Wochenbestand, Nachschub jeden Sonntag "
                        + c.lager.restockTime + " (" + c.lager.zone + "), Laden „" + c.lager.laden + "“.");
            }
            if (c.jobs != null && c.jobs.pool != null) {
                int before = c.jobs.pool.size();
                c.jobs.pool.removeIf(t -> t != null && MarktDefaults.isSampleJob(t.title, t.item));
                int removed = before - c.jobs.pool.size();
                if (removed > 0) out.add(removed + " Beispielaufträge aus dem Auftrags-Pool entfernt (eigene Vorlagen: " + c.jobs.pool.size() + ").");
            }
        }
        if (c.configVersion < 3 && c.lager != null && c.lager.items != null) {
            // Seit 0.7.0.s1: Verzauberungsbücher kauft Brandt nicht mehr an – nur Bücher ohne eigenen Ankauffaktor
            int books = 0;
            for (LagerItem i : c.lager.items) {
                if (i == null || !isEnchantedBook(i) || (Double.isFinite(i.spread) && i.spread >= 0)) continue;
                i.spread = 0;
                books++;
            }
            if (books > 0) out.add(books + " Verzauberungsbücher in Brandts Lager auf „nur Verkauf“ gestellt (spread 0).");
        }
        out.add("Einstellungen von Version " + c.configVersion + " auf " + MarktConfig.VERSION + " gebracht.");
        c.configVersion = MarktConfig.VERSION;
        return out;
    }

    /**
     * Schlüssel, die in einer gelesenen Datei fehlen und mit Standardwerten ergänzt werden (ohne Versionswechsel, seit
     * 0.7.1.s1). Gson setzt fehlende Felder schon beim Lesen auf den Standard; die Datei wird dann einmal neu geschrieben,
     * vorhandene Werte bleiben, wie sie sind.
     *
     * @return Meldungen fürs Log; leer = nichts zu ergänzen
     */
    public static List<String> missingKeys(JsonObject top) {
        List<String> out = new ArrayList<>();
        // Abschnitte „werkstatt“ (0.6.1.s1) und „tierheim“ (0.6.1.s2)
        if (!top.has("werkstatt")) out.add("Abschnitt „werkstatt“ (Brandts Werkstatt) mit Standardwerten ergänzt.");
        if (!top.has("tierheim")) out.add("Abschnitt „tierheim“ (Brandts Tierheim) mit Standardwerten ergänzt.");
        JsonElement ev = top.get("event");
        if (ev == null || !ev.isJsonObject() || !ev.getAsJsonObject().has("saleCapPerPair")) {
            out.add("„event.saleCapPerPair“ (Deckel für „Bester Umsatz“ je Paar und Tag) mit 20 ergänzt.");
        }
        return out;
    }

    /** Ware ist ein Verzauberungsbuch (Item-ID oder Stapel mit {@code "id": "minecraft:enchanted_book"}). */
    static boolean isEnchantedBook(LagerItem i) {
        String book = "minecraft:enchanted_book";
        if (book.equals(i.item) || "enchanted_book".equals(i.item)) return true;
        if (i.stack != null && i.stack.isJsonObject() && i.stack.getAsJsonObject().has("id")) {
            try {
                String id = i.stack.getAsJsonObject().get("id").getAsString();
                return book.equals(id) || "enchanted_book".equals(id);
            } catch (RuntimeException e) {
                return false;
            }
        }
        return false;
    }

    /** Ankauffaktor einer Ware säubern: NaN/negativ = −1 (Laden gilt), sonst höchstens 0,95 (seit 0.7.0.s1). */
    public static double wareSpread(double v) {
        return Double.isFinite(v) && v >= 0 ? StockMath.spread(v) : -1;
    }

    /** Offensichtliche Fehler reparieren (nach dem Laden). */
    public static void sanitize(MarktConfig c) {
        if (c.stalls == null) c.stalls = new Stalls();
        if (c.shop == null) c.shop = new Shop();
        if (c.buyer == null) c.buyer = new Buyer();
        if (c.jobs == null) c.jobs = new Jobs();
        if (c.snow == null) c.snow = new Snow();
        if (c.event == null) c.event = new Event();
        if (c.guide == null) c.guide = new Guide();
        if (c.lager == null) c.lager = new LagerConfig();
        sanitizeLager(c.lager);
        if (c.werkstatt == null) c.werkstatt = new WerkstattConfig();
        sanitizeWerkstatt(c.werkstatt);
        if (c.tierheim == null) c.tierheim = new TierheimConfig();
        sanitizeTierheim(c.tierheim);
        sanitizeEvent(c.event);
        if (c.title == null || c.title.isBlank()) c.title = "Weihnachtsmarkt";
        if (c.subtitle == null) c.subtitle = "";
        if (c.accent == null) c.accent = "#EE5A4F";
        sanitizeStalls(c.stalls);
        c.shop.feePercent = clamp(c.shop.feePercent, 0, 100);
        c.shop.maxOffers = Math.max(1, Math.min(48, c.shop.maxOffers));
        c.shop.maxPrice = Math.max(0.1, c.shop.maxPrice);
        c.shop.counterPrice = Math.max(0, c.shop.counterPrice);
        sanitizeBuyer(c.buyer);
        sanitizeJobs(c.jobs);
        c.snow.blocksPerPay = Math.max(1, c.snow.blocksPerPay);
        c.snow.pay = Math.max(0, c.snow.pay);
        c.snow.dailyMax = Math.max(0, c.snow.dailyMax);
    }

    private static void sanitizeEvent(Event e) {
        if (e.schedule == null) e.schedule = new ArrayList<>();
        if (e.announceMinutes == null) e.announceMinutes = new ArrayList<>();
        if (e.lotteryShares == null || e.lotteryShares.isEmpty()) e.lotteryShares = new ArrayList<>(List.of(100.0));
        if (e.prizes == null) e.prizes = new ArrayList<>();
        if (e.adventDays == null) e.adventDays = new ArrayList<>();
        e.adventDays.removeIf(d -> d == null || d.day < 1 || d.day > 24);
        for (AdventDay d : e.adventDays) {
            if (d.stack != null && d.stack.isJsonNull()) d.stack = null;
            if (d.item == null) d.item = "";
            if (d.text == null) d.text = "";
            d.coins = Math.max(0, d.coins);
            d.count = Math.max(0, Math.min(64 * 9, d.count));
        }
        if (e.atmosPreset == null) e.atmosPreset = "";
        e.defaultMinutes = Math.max(1, e.defaultMinutes);
        e.openingSeconds = Math.max(0, e.openingSeconds);
        e.finaleSeconds = Math.max(5, e.finaleSeconds);
        e.ticketPrice = Math.max(0, e.ticketPrice);
        e.maxTickets = Math.max(1, e.maxTickets);
        e.potPayoutPercent = clamp(e.potPayoutPercent, 0, 100);
        e.giftReward = Math.max(0, e.giftReward);
        e.saleCapPerPair = Double.isFinite(e.saleCapPerPair) ? Math.max(0, e.saleCapPerPair) : 20.0;
        e.musicVolume = (float) clamp(e.musicVolume, 0, 4);
        e.musicPauseSeconds = Math.max(0, e.musicPauseSeconds);
        e.musicTicksPerEighth = Math.max(1, Math.min(20, e.musicTicksPerEighth));
    }

    private static void sanitizeStalls(Stalls st) {
        st.periodMinutes = Math.max(1, st.periodMinutes);
        if (st.periodName == null || st.periodName.isBlank()) st.periodName = "Tag";
        if (st.periodNamePlural == null || st.periodNamePlural.isBlank()) st.periodNamePlural = st.periodName;
        st.maxPerPlayer = Math.max(0, st.maxPerPlayer);
        st.maxHelpers = Math.max(0, st.maxHelpers);
        st.buybackPercent = clamp(st.buybackPercent, 0, 100);
        st.rentRefundPercent = clamp(st.rentRefundPercent, 0, 100);
        st.maxVolume = Math.max(1, st.maxVolume);
    }

    private static void sanitizeBuyer(Buyer b) {
        b.recoverMinutes = Math.max(1, b.recoverMinutes);
        b.minFactor = clamp(b.minFactor, 0, 1);
        if (b.items == null) b.items = new ArrayList<>();
        b.items.removeIf(i -> i == null || i.item == null || i.item.isBlank());
        for (BuyerItem i : b.items) {
            if (i.name == null) i.name = "";
            i.bundle = Math.max(1, Math.min(64 * 36, i.bundle));
            i.price = Math.max(0, i.price);
            i.demand = Math.max(1, i.demand);
            i.dailyLimit = Math.max(0, i.dailyLimit);
        }
    }

    private static void sanitizeJobs(Jobs j) {
        j.active = Math.max(0, Math.min(12, j.active));
        j.slots = Math.max(1, j.slots);
        j.refreshMinutes = Math.max(1, j.refreshMinutes);
        j.maxPerPlayer = Math.max(0, j.maxPerPlayer);
        j.playerJobHours = Math.max(1, j.playerJobHours);
        j.maxReward = Math.max(0.1, j.maxReward);
        if (j.pool == null) j.pool = new ArrayList<>();
        j.pool.removeIf(t -> t == null || t.item == null || t.item.isBlank());
        for (JobTemplate t : j.pool) {
            if (t.title == null || t.title.isBlank()) t.title = "Lieferung";
            t.count = Math.max(1, Math.min(64 * 36, t.count));
            t.reward = Math.max(0.1, t.reward);
            t.weight = Math.max(1, t.weight);
        }
    }

    static void sanitizeWerkstatt(WerkstattConfig w) {
        w.minutes = Math.max(1, Math.min(7 * 24 * 60, w.minutes));
        w.maxOrders = Math.max(1, Math.min(27, w.maxOrders));
        if (w.base == null) w.base = WerkstattConfig.defaultBase();
        w.base.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        w.base.replaceAll((k, v) -> Double.isFinite(v) ? Math.max(0, Math.min(10_000, v)) : 1.0);
        if (w.items == null) w.items = WerkstattConfig.defaultItems();
        w.items.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || e.getValue().isBlank());
        w.wearFactor = Double.isFinite(w.wearFactor) ? Math.max(0, Math.min(100, w.wearFactor)) : 1.0;
        w.enchantedPercent = Double.isFinite(w.enchantedPercent) ? Math.max(0, Math.min(1000, w.enchantedPercent)) : 25.0;
        if (w.npc == null || w.npc.isBlank()) w.npc = "Brandt";
        if (w.place == null) w.place = "";
    }

    static void sanitizeTierheim(TierheimConfig t) {
        t.perWeek = Math.max(1, Math.min(7, t.perWeek));
        t.maxPets = Math.max(1, Math.min(20, t.maxPets));
        t.weekStart = t.weekStart == null || t.weekStart.isBlank() ? "montag" : t.weekStart.trim().toLowerCase(Locale.ROOT);
        t.weekTime = Restock.time(t.weekTime == null ? "" : t.weekTime, LocalTime.of(5, 0)).toString();
        t.zone = Restock.zone(t.zone).getId();
        t.offerSeconds = Math.max(30, Math.min(1800, t.offerSeconds));
        if (t.npc == null || t.npc.isBlank()) t.npc = "Brandt";
        if (t.arten == null) t.arten = new LinkedHashMap<>();
        t.arten.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || Tierheim.Art.of(e.getKey()) == null);
        for (Tierheim.Art a : Tierheim.Art.values()) {
            TierheimConfig.TierArt x = t.arten.computeIfAbsent(a.key, k -> new TierheimConfig.TierArt(TierheimConfig.defaultPrice(a), a.label));
            x.price = Double.isFinite(x.price) ? Math.max(0, Math.min(100_000, Math.round(x.price * 10) / 10.0)) : TierheimConfig.defaultPrice(a);
            if (x.name == null || x.name.isBlank()) x.name = a.label;
        }
    }

    private static void sanitizeLager(LagerConfig l) {
        if (l.laden == null || !l.laden.matches("[a-z0-9_]{1,32}")) l.laden = "materiallager";
        if (l.name == null) l.name = "";
        if (l.subtitle == null) l.subtitle = "";
        l.restockDay = Restock.day(l.restockDay == null ? "" : l.restockDay, DayOfWeek.SUNDAY).name();
        l.restockTime = Restock.time(l.restockTime == null ? "" : l.restockTime, LocalTime.of(6, 0)).toString();
        l.zone = Restock.zone(l.zone).getId();
        l.spread = StockMath.spread(l.spread);
        l.capacityFactor = Double.isFinite(l.capacityFactor) ? Math.max(1, Math.min(100, l.capacityFactor)) : 2.0;
        if (l.items == null) l.items = new ArrayList<>();
        l.items.removeIf(i -> i == null || ((i.item == null || i.item.isBlank()) && (i.stack == null || i.stack.isJsonNull())));
        for (LagerItem i : l.items) {
            if (i.item == null) i.item = "";
            if (i.name == null) i.name = "";
            if (i.stack != null && i.stack.isJsonNull()) i.stack = null;
            i.unit = Math.max(1, Math.min(64 * 9, i.unit));
            i.price = Double.isFinite(i.price) ? Math.max(0.1, Math.min(1_000_000, i.price)) : 0.1;
            i.weekly = Math.max(0, Math.min(10_000_000, i.weekly));
            i.capacity = Math.max(0, Math.min(20_000_000, i.capacity));
            i.spread = wareSpread(i.spread);
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }
}
