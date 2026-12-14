package de.twogg.markt;

import de.twogg.economy.api.Economy;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.MarktConfigCheck;
import de.twogg.markt.core.MarktData;
import de.twogg.markt.core.MarktDefaults;
import de.twogg.markt.data.Store;
import de.twogg.markt.server.BoardService;
import de.twogg.markt.server.BuyerService;
import de.twogg.markt.server.EventService;
import de.twogg.markt.server.Holograms;
import de.twogg.markt.server.LadenService;
import de.twogg.markt.server.LagerService;
import de.twogg.markt.server.Outlines;
import de.twogg.markt.server.StallAblauf;
import de.twogg.markt.server.WerkstattService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.time.LocalDate;

/** Laufender Zustand des Markts: Einstellungen, Weltdaten, Takt, Speichern. Alles im Server-Thread. */
public final class MarktRuntime {
    private static MinecraftServer server;
    private static MarktConfig config = MarktDefaults.defaults();
    private static MarktData data = new MarktData();
    private static boolean dirty;
    private static boolean saveSoon;
    private static long ticks;

    private MarktRuntime() {}

    public static void start(MinecraftServer s) {
        server = s;
        MarktConfig c = Store.loadConfig();
        config = c == null ? MarktDefaults.defaults() : c;
        data = Store.loadData(dir());
        // Seit 0.6.0: Weltdaten einmal umstellen (Beispielaufträge, unbegrenzter Vorrat in Brandts Lager), vorher Kopie
        if (data.version < MarktData.VERSION) {
            Store.keepCopy(dir().resolve("markt.json"), Store.MIGRATION_SUFFIX);
            for (String m : data.migrate(config)) TwoggMarkt.LOGGER.info("Markt-Weltdaten: {}", m);
            dirty = true;
            saveSoon = true;
        }
        // Seit 0.7.1.s1: Stände ohne gespeicherten Mietbetrag (ältere Weltdaten) einmal konservativ umrechnen
        int rents = 0;
        for (var p : data.plots.values()) {
            if (!p.migrateRent(now(), periodMs())) continue;
            dirty = true;
            if (p.rentPaid > 0) rents++;
        }
        if (rents > 0) TwoggMarkt.LOGGER.info("Markt-Weltdaten: Mietbetrag für {} laufende Mieten aus Restzeit und Zeitraumpreis übernommen.", rents);
        for (String m : LagerService.sync()) TwoggMarkt.LOGGER.info("Brandts Lager: {}", m);
        rollDay();
        BoardService.refreshIfDue(true);
        TwoggMarkt.LOGGER.info("Markt geöffnet: {} Stände, {} Räumzonen, {} Aufträge", data.plots.size(), data.zones.size(), data.jobs.size());
    }

    public static void stop() {
        save();
        server = null;
    }

    public static boolean running() {
        return server != null;
    }

    public static MinecraftServer server() {
        return server;
    }

    /** Spieler, der gerade online ist (Name), sonst {@code null} – auch ohne laufenden Server. */
    public static ServerPlayer online(String name) {
        return server == null ? null : server.getPlayerList().getPlayer(name);
    }

    public static MarktConfig config() {
        return config;
    }

    public static MarktData data() {
        return data;
    }

    public static Path dir() {
        return server.getWorldPath(LevelResource.ROOT).resolve("twogg-markt");
    }

    public static void markDirty() {
        dirty = true;
    }

    /**
     * Nach einer Auszahlung: am Ende des Ticks speichern. Sonst stünde nach einem Absturz die Kasse (oder der Auftrag)
     * wieder im alten Zustand, während das Geld schon bei der Bank liegt – und würde ein zweites Mal ausgezahlt.
     */
    public static void saveSoon() {
        dirty = true;
        saveSoon = true;
    }

    /** Steht ein Speichern am Ende des Ticks an ({@link #saveSoon})? Für Spieltests. */
    public static boolean saveQueued() {
        return saveSoon;
    }

    public static void save() {
        if (server == null) return;
        Store.saveData(dir(), data);
        dirty = false;
        saveSoon = false;
    }

    /** Einstellungen neu einlesen. false, wenn die Datei fehlerhaft ist (dann bleibt alles, wie es war). */
    public static boolean reload() {
        MarktConfig c = Store.loadConfig();
        if (c == null) return false;
        config = c;
        if (server != null) for (String m : LagerService.sync()) TwoggMarkt.LOGGER.info("Brandts Lager: {}", m);
        return true;
    }

    /** Einstellungen ändern (Admin-Fenster) und schreiben. */
    public static void saveConfig() {
        MarktConfigCheck.sanitize(config);
        Store.saveConfig(config);
    }

    public static void tick() {
        if (server == null) return;
        ticks++;
        EventService.musicTick();
        if (ticks % 10 == 0) Outlines.tick(server);
        if (ticks % 20 == 0) EventService.tick();
        if (ticks % 100 == 0) {
            rollDay();
            StallAblauf.checkExpiry();
            BoardService.refreshIfDue(false);
            BoardService.expirePlayerJobs();
            BuyerService.decay();
            LadenService.deliveries();
            WerkstattService.tick();
            Holograms.tick();
        }
        if (saveSoon || (dirty && ticks % 600 == 0)) save();
    }

    private static void rollDay() {
        String today = LocalDate.now().toString();
        if (!today.equals(data.day)) {
            data.day = today;
            data.daily.clear();
            dirty = true;
        }
    }

    public static long now() {
        return System.currentTimeMillis();
    }

    public static long periodMs() {
        return config.stalls.periodMinutes * MarketMath.MINUTE;
    }

    public static double rate() {
        return Economy.available() ? Economy.rate() : 10.0;
    }

    public static String fmt(long tenths) {
        return Economy.available() ? Economy.format(tenths) : MarketMath.coins(tenths) + " Coins";
    }

    public static String unit() {
        try {
            String one = Economy.format(10);
            int i = one.indexOf(' ');
            return i < 0 ? "" : one.substring(i + 1);
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static int accent() {
        try {
            return 0xFF000000 | Integer.parseInt(config.accent.replace("#", "").trim(), 16);
        } catch (RuntimeException e) {
            return 0xFFEE5A4F;
        }
    }

    public static String periods(int n) {
        return n + " " + (n == 1 ? config.stalls.periodName : config.stalls.periodNamePlural);
    }
}
