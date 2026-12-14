package de.twogg.markt.core;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Einstellungen des Markts ({@code config/twogg-markt/markt.json}). Beträge in Coins mit höchstens einer
 * Nachkommastelle, Preise für Stände in der Referenzwährung (€) des Economy-Profils.
 */
public final class MarktConfig {
    /**
     * Stand der Einstellungsdatei: 0 = vor 0.6.0 (Feld fehlt), 2 = seit 0.6.0, 3 = seit 0.7.0.s1 (Verzauberungsbücher in
     * Brandts Lager ohne Ankauf). Siehe {@link MarktConfigCheck#migrate}.
     */
    public static final int VERSION = 3;
    public int configVersion;

    public String title = "Weihnachtsmarkt";
    public String subtitle = "Winterland";
    /** Akzentfarbe der Fenster. */
    public String accent = "#EE5A4F";

    public Stalls stalls = new Stalls();
    public Shop shop = new Shop();
    public Buyer buyer = new Buyer();
    public Jobs jobs = new Jobs();
    public Snow snow = new Snow();
    public Event event = new Event();
    /** Markt-Handbuch (seit 0.3.0): Buch zum Durchblättern. */
    public Guide guide = new Guide();
    /**
     * Brandts Lager (seit 0.6.0): Waren mit begrenztem Bestand im Laden {@link LagerConfig#laden}, jede Woche aufgefüllt.
     * {@code null} nur in Dateien von vor 0.6.0 – {@link MarktConfigCheck#migrate} setzt dann die Vorlage ein.
     */
    public LagerConfig lager;
    /**
     * Brandts Werkstatt (seit 0.6.1.s1): beschädigte Werkzeuge, Waffen und Rüstung gegen Gebühr oder Werkstattmarke
     * reparieren lassen. Fehlt der Abschnitt in einer älteren Datei, gelten diese Standardwerte (und er wird ergänzt).
     */
    public WerkstattConfig werkstatt = new WerkstattConfig();
    /**
     * Brandts Tierheim (seit 0.6.1.s2): Haustiere bei Brandt adoptieren. Fehlt der Abschnitt in einer älteren Datei,
     * gelten diese Standardwerte (und er wird ergänzt).
     */
    public TierheimConfig tierheim = new TierheimConfig();

    public static final class Guide {
        /** Jeder Spieler bekommt das Handbuch beim ersten Betreten des Servers (einmal). */
        public boolean giveOnJoin = true;
    }

    public static final class Stalls {
        /** Länge eines Mietzeitraums in Echtzeit-Minuten (1440 = ein Tag). */
        public int periodMinutes = 1440;
        /** Anzeigename des Zeitraums („Tag“, „Woche“ …), Mehrzahl mit „e“/„n“ wird nicht gebildet. */
        public String periodName = "Tag";
        public String periodNamePlural = "Tage";
        /** So viele Stände darf ein Spieler gleichzeitig haben (gemietet + gekauft). */
        public int maxPerPlayer = 1;
        /** Helfer pro Stand (dürfen bauen, Kisten öffnen, die Theke bedienen). */
        public int maxHelpers = 4;
        /** Rückkauf eines gekauften Stands: so viel Prozent des Kaufpreises gibt es zurück. */
        public double buybackPercent = 50.0;
        /** Kündigung einer Miete: Erstattung ganzer, nicht angefangener Zeiträume in Prozent. */
        public double rentRefundPercent = 50.0;
        /** Beim Freiwerden den Stand auf den Zustand beim Einzeichnen zurücksetzen (Kisteninhalt geht verloren!). */
        public boolean resetOnRelease = false;
        /** Freie Stände sind geschützt: nur Admins bauen darin. */
        public boolean protectFree = true;
        /** Bezahlen mit Bargeld erlaubt (sonst nur vom Konto). */
        public boolean allowCash = true;
        /** Größter Stand beim Einzeichnen (Blöcke Grundfläche × Höhe). */
        public int maxVolume = 32 * 32 * 24;
        /** Hinweis in der Aktionsleiste beim Betreten eines Stands. */
        public boolean enterHint = true;
        /** Schwebende Schrift über jedem Stand (Name, Status, Preis bzw. Besitzer und Angebote). */
        public boolean holograms = true;
        /** Höhe des Hologramms über der Oberkante des Stands in Blöcken. */
        public double hologramOffset = 0.6;
    }

    public static final class Shop {
        /** Marktgebühr auf jeden Verkauf an der Theke in Prozent; sie wird vernichtet (Geld verlässt den Umlauf). */
        public double feePercent = 5.0;
        public int maxOffers = 12;
        /** Höchstpreis pro Kauf in Coins. */
        public double maxPrice = 500.0;
        /** Preis einer zusätzlichen Verkaufstheke in € (die erste gibt es beim Anmieten dazu). */
        public double counterPrice = 20.0;
    }

    public static final class Buyer {
        public boolean enabled = true;
        /** Bedarf erholt sich über so viele Minuten vollständig (Preis steigt wieder). */
        public int recoverMinutes = 1440;
        /** Tiefster Preis bei gesättigtem Bedarf, Anteil des Grundpreises. */
        public double minFactor = 0.3;
        /** Auszahlung als Bargeld statt aufs Konto. */
        public boolean payCash = false;
        public List<BuyerItem> items = new ArrayList<>();
    }

    public static final class BuyerItem {
        public String item = "";
        /** Anzeigename; leer = Name des Items. */
        public String name = "";
        /** Stück pro Ankauf. */
        public int bundle = 1;
        /** Coins pro Bündel bei vollem Bedarf. */
        public double price = 0.1;
        /** Bündel pro Tag, die der Markt zum vollen Preis braucht (danach fällt der Preis). */
        public int demand = 64;
        /** Bündel pro Spieler und Tag, 0 = unbegrenzt. */
        public int dailyLimit = 64;

        public BuyerItem() {}

        public BuyerItem(String item, String name, int bundle, double price, int demand, int dailyLimit) {
            this.item = item;
            this.name = name;
            this.bundle = bundle;
            this.price = price;
            this.demand = demand;
            this.dailyLimit = dailyLimit;
        }
    }

    public static final class Jobs {
        public boolean enabled = true;
        /** So viele Marktaufträge hängen gleichzeitig am Brett. */
        public int active = 4;
        /** So viele Spieler können denselben Marktauftrag erledigen (jeder einmal). */
        public int slots = 3;
        /** Neue Marktaufträge nach so vielen Minuten. */
        public int refreshMinutes = 1440;
        /** Spieler dürfen selbst Aufträge aushängen (Belohnung wird beim Aushängen vom Konto eingezogen). */
        public boolean playerJobs = true;
        public int maxPerPlayer = 3;
        /** Spieleraufträge laufen nach so vielen Stunden ab, die Belohnung geht zurück. */
        public int playerJobHours = 72;
        public double maxReward = 200.0;
        public List<JobTemplate> pool = new ArrayList<>();
    }

    public static final class JobTemplate {
        public String title = "";
        public String item = "";
        public int count = 1;
        public double reward = 1.0;
        public int weight = 1;

        public JobTemplate() {}

        public JobTemplate(String title, String item, int count, double reward) {
            this.title = title;
            this.item = item;
            this.count = count;
            this.reward = reward;
        }
    }

    public static final class Snow {
        public boolean enabled = true;
        /** Bezahlt wird je so viele geräumte Schneeblöcke (Schneeschicht oder Schneeblock). */
        public int blocksPerPay = 8;
        public double pay = 0.1;
        /** Höchstens so viel pro Spieler und Tag. */
        public double dailyMax = 3.0;
    }

    public static final class Event {
        public boolean enabled = true;
        /**
         * Öffnungszeiten, z. B. "Fr 18:00-21:00", "Sa,So 16:00-20:00", "täglich 18:00-20:00", "24.12. 16:00-19:00".
         * Leer (Standard): Der Markt öffnet nur per /markt event start.
         */
        public List<String> schedule = new ArrayList<>();
        /** Dauer bei /markt event start ohne Angabe. */
        public int defaultMinutes = 120;
        public int openingSeconds = 60;
        public int finaleSeconds = 90;
        /** Theke, Ankauf und Auftragsbrett nur während des Events offen. */
        public boolean onlyDuringEvent = false;
        public boolean bossbar = true;
        /** Ankündigung so viele Minuten vor dem Start nach Öffnungszeiten. */
        public List<Integer> announceMinutes = new ArrayList<>(List.of(15, 5, 1));

        // Losbude
        public boolean lottery = true;
        /** Preis eines Loses in €. */
        public double ticketPrice = 5.0;
        public int maxTickets = 10;
        /** So viel Prozent des Topfs werden ausgeschüttet, der Rest wird vernichtet. */
        public double potPayoutPercent = 80.0;
        /** Aufteilung der Ausschüttung auf Platz 1, 2, 3 … in Prozent. */
        public List<Double> lotteryShares = new ArrayList<>(List.of(50.0, 30.0, 20.0));

        // Geschenkesuche
        public double giftReward = 0.5;

        // Wichteln
        public boolean wichteln = true;

        // Adventskalender (1.–24. Dezember)
        public boolean advent = true;
        public List<AdventDay> adventDays = new ArrayList<>();

        // Wettbewerb
        public boolean vote = true;
        /**
         * „Bester Umsatz“ (seit 0.7.1.s1): Käufe eines Käufers beim selben Verkäufer zählen je Eventtag zusammen höchstens
         * bis zu diesem Betrag in Coins. 0 = Umsatz zählt nicht für die Bestenliste.
         */
        public double saleCapPerPair = 20.0;
        /** Preise in Coins für Platz 1, 2, 3 in jeder Kategorie. */
        public List<Double> prizes = new ArrayList<>(List.of(10.0, 5.0, 2.5));

        // Atmosphäre
        /** TwoGG-Atmos-Preset für Spieler im Marktgelände während des Events; leer = aus. */
        public String atmosPreset = "draussen_klar";
        public boolean music = true;
        public float musicVolume = 0.6f;
        /** Pause zwischen zwei Liedern in Sekunden. */
        public int musicPauseSeconds = 40;
        /** Tempo: Ticks pro Achtelnote. */
        public int musicTicksPerEighth = 4;
        public boolean weatherSnow = true;
        public boolean fireworks = true;
    }

    public static final class AdventDay {
        public int day;
        public double coins;
        public String item = "";
        public int count = 1;
        public String text = "";
        /**
         * Seit 0.6.0: kompletter Stapel (ItemStack-JSON mit Anzahl und Daten wie Verzauberungen oder Namen), gesetzt per
         * {@code /markt advent item <tag>} oder in der Marktverwaltung aus der Hand. Hat Vorrang vor {@link #item}/{@link #count}.
         */
        public JsonElement stack;

        public AdventDay() {}

        public AdventDay(int day, double coins, String item, int count, String text) {
            this.day = day;
            this.coins = coins;
            this.item = item;
            this.count = count;
            this.text = text;
        }
    }

    public AdventDay advent(int day) {
        for (AdventDay d : event.adventDays) if (d.day == day) return d;
        return null;
    }

    /** Türchen zum Bearbeiten (seit 0.6.0): vorhandenes oder ein neues, leeres (1–24), sortiert eingefügt. */
    public AdventDay adventOrCreate(int day) {
        if (day < 1 || day > 24) throw new IllegalArgumentException("Türchen 1 bis 24.");
        AdventDay d = advent(day);
        if (d != null) return d;
        d = new AdventDay(day, 0, "", 0, "");
        event.adventDays.add(d);
        event.adventDays.sort(Comparator.comparingInt(x -> x.day));
        return d;
    }

    public BuyerItem buyerItem(String item) {
        for (BuyerItem i : buyer.items) if (i.item.equals(item)) return i;
        return null;
    }

}
