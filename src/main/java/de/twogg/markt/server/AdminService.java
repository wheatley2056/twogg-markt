package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.Box;
import de.twogg.markt.core.Job;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.MarktConfigCheck;
import de.twogg.markt.core.MarktData;
import de.twogg.markt.core.Plot;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Screens;
import de.twogg.markt.net.Views;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Set;

/** Marktverwaltung (Fenster „admin“, Toolbox-Kachel, {@code /markt admin}). Jede Aktion prüft die Rechte neu. */
public final class AdminService {
    private AdminService() {}

    public static boolean isAdmin(ServerPlayer p) {
        return Commands.LEVEL_GAMEMASTERS.check(p.permissions());
    }

    public static void open(ServerPlayer p) {
        if (!Send.canOpen(p)) return;
        Sessions.open(p, Screens.ADMIN, null, null, null);
        send(p, "", false);
    }

    public static void send(ServerPlayer p, String msg, boolean error) {
        Views.View v = Send.base(p, Screens.ADMIN, msg, error);
        if (!isAdmin(p)) {
            v.allowed = false;
            v.message = "Nur für Admins.";
            Send.send(p, v);
            return;
        }
        long now = MarktRuntime.now();
        MarktData d = MarktRuntime.data();
        MarktConfig c = MarktRuntime.config();
        for (Plot plot : d.plots.values()) v.plots.add(StallService.line(plot, "", now));
        for (MarktData.Zone z : d.zones.values()) {
            Views.ZoneLine l = new Views.ZoneLine();
            l.id = z.id;
            l.name = z.name;
            l.size = z.box.size();
            l.pos = z.box.toString();
            v.zones.add(l);
        }
        v.selection = selection(p, d);
        var reg = p.level().registryAccess();
        buyerLines(v, c, d, reg);
        jobLines(v, d, reg, now);
        v.jobRefreshIn = Math.max(0, d.lastJobRefresh + c.jobs.refreshMinutes * MarketMath.MINUTE - now);
        v.settings = settings(c);
        v.event = EventAnzeige.info(p, true);
        for (int day = 1; day <= 24; day++) v.advent.add(adventDoor(reg, c.advent(day), day));
        ItemStack hand = p.getMainHandItem();
        if (!hand.isEmpty()) {
            v.hand = Stacks.id(hand);
            v.handName = hand.getHoverName().getString();
        }
        Send.send(p, v);
    }

    /** Auswahl mit dem Marktplaner, oder {@code null}. */
    private static Views.Selection selection(ServerPlayer p, MarktData d) {
        Selections.Sel s = Selections.get(p);
        if (s == null) return null;
        Views.Selection sel = new Views.Selection();
        sel.a = s.a == null ? "" : s.a.getX() + " " + s.a.getY() + " " + s.a.getZ();
        sel.b = s.b == null ? "" : s.b.getX() + " " + s.b.getY() + " " + s.b.getZ();
        sel.complete = s.complete();
        Box box = s.box();
        if (box != null) {
            sel.size = box.size();
            sel.volume = box.volume();
            for (Plot o : d.plots.values()) if (o.box.intersects(box)) { sel.overlap = o.name; break; }
        }
        return sel;
    }

    private static void buyerLines(Views.View v, MarktConfig c, MarktData d, HolderLookup.Provider reg) {
        for (MarktConfig.BuyerItem bi : c.buyer.items) {
            Item item = Stacks.item(bi.item);
            Views.BuyerLine l = new Views.BuyerLine();
            l.item = item == null ? "" : Stacks.toString(reg, new ItemStack(item));
            l.name = bi.item;
            l.bundle = bi.bundle;
            l.basePrice = MarketMath.tenths(bi.price);
            l.price = BuyerService.price(bi);
            l.demand = bi.demand;
            l.left = bi.dailyLimit;
            l.sold = d.sold.getOrDefault(bi.item, 0.0);
            v.buyerItems.add(l);
        }
    }

    private static void jobLines(Views.View v, MarktData d, HolderLookup.Provider reg, long now) {
        for (Job j : d.jobs) {
            Item item = Stacks.item(j.item);
            Views.JobLine l = new Views.JobLine();
            l.id = j.id;
            l.title = j.title;
            l.item = item == null ? "" : Stacks.toString(reg, new ItemStack(item));
            l.itemName = j.item;
            l.count = j.count;
            l.reward = j.reward;
            l.remaining = j.remaining();
            l.slots = j.slots;
            l.system = j.system;
            l.poster = j.system ? "Markt" : j.posterName;
            l.expiresIn = j.expires <= 0 ? 0 : j.expires - now;
            v.jobs.add(l);
        }
    }

    private static Views.Settings settings(MarktConfig c) {
        Views.Settings st = new Views.Settings();
        st.periodMinutes = c.stalls.periodMinutes;
        st.maxPerPlayer = c.stalls.maxPerPlayer;
        st.maxHelpers = c.stalls.maxHelpers;
        st.maxOffers = c.shop.maxOffers;
        st.feePercent = c.shop.feePercent;
        st.buybackPercent = c.stalls.buybackPercent;
        st.rentRefundPercent = c.stalls.rentRefundPercent;
        st.counterPrice = c.shop.counterPrice;
        st.resetOnRelease = c.stalls.resetOnRelease;
        st.holograms = c.stalls.holograms;
        st.protectFree = c.stalls.protectFree;
        st.allowCash = c.stalls.allowCash;
        st.buyerEnabled = c.buyer.enabled;
        st.buyerPayCash = c.buyer.payCash;
        st.jobsEnabled = c.jobs.enabled;
        st.playerJobs = c.jobs.playerJobs;
        st.snowEnabled = c.snow.enabled;
        st.jobsActive = c.jobs.active;
        st.jobsSlots = c.jobs.slots;
        st.snowPay = c.snow.pay;
        st.snowDailyMax = c.snow.dailyMax;
        st.snowBlocksPerPay = c.snow.blocksPerPay;
        return st;
    }

    public static void handle(ServerPlayer p, Views.Action act) {
        if ("close".equals(act.a)) {
            Sessions.close(p, Screens.ADMIN, act.session);
            return;
        }
        if (!isAdmin(p)) {
            send(p, "", true);
            return;
        }
        if (Sessions.check(p, Screens.ADMIN) == null) Sessions.open(p, Screens.ADMIN, null, null, null);
        String msg;
        try {
            msg = run(p, act);
        } catch (IllegalArgumentException e) {
            send(p, e.getMessage(), true);
            return;
        }
        if (!msg.isEmpty()) {
            MarktRuntime.markDirty();
            TwoggMarkt.LOGGER.info("Markt-Admin {}: {} {}", p.getGameProfile().name(), act.a, act.plot == null ? "" : act.plot);
        }
        send(p, msg, false);
        if (!msg.isEmpty()) StallService.refreshOpen();
    }

    static IllegalArgumentException err(String m) {
        return new IllegalArgumentException(m);
    }

    static Plot plot(Views.Action act) {
        Plot plot = act.plot == null ? null : MarktRuntime.data().plots.get(act.plot);
        if (plot == null) throw err("Diesen Stand gibt es nicht.");
        return plot;
    }

    /** Führt die Aktion aus; Rückgabe = Meldung (leer = nur Ansicht). Fehler als IllegalArgumentException. */
    static String run(ServerPlayer p, Views.Action act) {
        MarktData d = MarktRuntime.data();
        MarktConfig c = MarktRuntime.config();
        String a = act.a == null ? "open" : act.a;
        switch (a) {
            case "open", "refresh" -> { return ""; }
            case "sel_expand", "sel_clear", "plot_create", "zone_create", "zone_delete", "plot_delete", "plot_evict",
                 "plot_reset", "plot_snapshot" -> { return AdminAktionen.auswahl(p, act, a, d, c); }
            case "plot_mode", "plot_rent", "plot_buy", "plot_periods", "plot_name", "plot_note", "plot_extend",
                 "plot_tp", "plot_show" -> { return AdminAktionen.stand(p, act, a, d, c); }
            case "buyer_add", "buyer_edit", "buyer_remove", "jobs_reroll", "job_remove" -> { return AdminAktionen.ankauf(p, act, a, d, c); }
            case "atmos", "setting", "event_start", "event_stop", "event_abort", "area_set", "area_clear",
                 "leaderboard_here", "leaderboard_remove" -> { return AdminAktionen.event(p, act, a, d, c); }
            case "advent_item", "advent_clear", "advent_coins", "advent_text", "advent_default", "advent_reopen" -> { return AdminAktionen.advent(p, act, a, d, c); }
            case "reload" -> {
                if (!MarktRuntime.reload()) throw err("Einstellungen fehlerhaft, nichts geändert (siehe Log).");
                return "Einstellungen neu geladen.";
            }
            default -> { return ""; }
        }
    }

    static int day(Views.Action act) {
        if (act.count < 1 || act.count > 24) throw err("Türchen 1 bis 24.");
        return act.count;
    }

    /** Türchen für die Marktverwaltung und {@code /markt advent liste}. */
    static Views.AdventDoor adventDoor(HolderLookup.Provider reg, MarktConfig.AdventDay a, int day) {
        Views.AdventDoor door = new Views.AdventDoor();
        door.day = day;
        door.state = "ADMIN";
        if (a == null) {
            door.text = "leer";
            return door;
        }
        door.coins = MarketMath.tenths(a.coins);
        door.note = a.text;
        ItemStack gift = ActivityService.gift(reg, a);
        if (!gift.isEmpty()) {
            door.item = Stacks.preview(reg, gift.copyWithCount(1));
            door.count = gift.getCount();
            door.itemName = gift.getHoverName().getString();
        } else if (!a.item.isBlank() && a.count > 0) {
            door.itemName = a.item + " (unbekannt)";
            door.count = a.count;
        }
        String r = ActivityService.reward(a);
        door.text = r.isBlank() ? "leer" : r;
        return door;
    }

    public static Plot createPlot(ServerPlayer p, String name, double rent, double buy) {
        MarktData d = MarktRuntime.data();
        MarktConfig c = MarktRuntime.config();
        Selections.Sel s = Selections.get(p);
        if (s == null || !s.complete()) throw err("Erst mit dem Marktplaner zwei Ecken setzen.");
        Box box = s.box();
        if (box.volume() > c.stalls.maxVolume) throw err("Zu groß: " + box.volume() + " Blöcke (höchstens " + c.stalls.maxVolume + ").");
        for (Plot o : d.plots.values()) if (o.box.intersects(box)) throw err("Überschneidet sich mit „" + o.name + "“.");
        String nm = name == null || name.isBlank() ? "Stand " + (d.plots.size() + 1) : name.trim();
        if (nm.length() > 32) nm = nm.substring(0, 32);
        String id = uniqueId(MarketMath.slug(nm), d.plots.keySet());
        Plot plot = new Plot();
        plot.id = id;
        plot.name = nm;
        plot.box = box;
        if (rent > 0) plot.rentPrice = rent;
        if (buy > 0) plot.buyPrice = buy;
        d.plots.put(id, plot);
        Snapshots.take(plot);
        Selections.clear(p);
        MarktRuntime.markDirty();
        return plot;
    }

    static String uniqueId(String base, Set<String> taken) {
        String b = base.isEmpty() ? "stand" : base;
        String id = b;
        for (int i = 2; taken.contains(id); i++) id = b + "_" + i;
        return id;
    }

    static String modeName(Plot.Mode m) {
        return switch (m) {
            case RENT -> "nur Miete";
            case BUY -> "nur Kauf";
            case BOTH -> "Miete oder Kauf";
            case LOCKED -> "gesperrt";
        };
    }

    static String euro(double v) {
        return String.format(Locale.GERMANY, "%.2f €", v);
    }

    static String setting(MarktConfig c, String key, double v, boolean flag) {
        switch (key) {
            case "periodMinutes" -> c.stalls.periodMinutes = (int) Math.max(1, v);
            case "maxPerPlayer" -> c.stalls.maxPerPlayer = (int) Math.max(0, v);
            case "maxHelpers" -> c.stalls.maxHelpers = (int) Math.max(0, v);
            case "maxOffers" -> c.shop.maxOffers = (int) Math.max(1, v);
            case "feePercent" -> c.shop.feePercent = v;
            case "buybackPercent" -> c.stalls.buybackPercent = v;
            case "rentRefundPercent" -> c.stalls.rentRefundPercent = v;
            case "counterPrice" -> c.shop.counterPrice = v;
            case "jobsActive" -> c.jobs.active = (int) v;
            case "jobsSlots" -> c.jobs.slots = (int) v;
            case "snowPay" -> c.snow.pay = v;
            case "snowDailyMax" -> c.snow.dailyMax = v;
            case "snowBlocksPerPay" -> c.snow.blocksPerPay = (int) v;
            case "resetOnRelease" -> c.stalls.resetOnRelease = flag;
            case "protectFree" -> c.stalls.protectFree = flag;
            case "allowCash" -> c.stalls.allowCash = flag;
            case "buyerEnabled" -> c.buyer.enabled = flag;
            case "buyerPayCash" -> c.buyer.payCash = flag;
            case "jobsEnabled" -> c.jobs.enabled = flag;
            case "playerJobs" -> c.jobs.playerJobs = flag;
            case "snowEnabled" -> c.snow.enabled = flag;
            case "holograms" -> c.stalls.holograms = flag;
            case "eventEnabled" -> c.event.enabled = flag;
            case "music" -> c.event.music = flag;
            case "bossbar" -> c.event.bossbar = flag;
            case "onlyDuringEvent" -> c.event.onlyDuringEvent = flag;
            case "weatherSnow" -> c.event.weatherSnow = flag;
            case "fireworks" -> c.event.fireworks = flag;
            case "lottery" -> c.event.lottery = flag;
            case "wichteln" -> c.event.wichteln = flag;
            case "vote" -> c.event.vote = flag;
            case "advent" -> c.event.advent = flag;
            case "ticketPrice" -> c.event.ticketPrice = v;
            case "giftReward" -> c.event.giftReward = v;
            case "defaultMinutes" -> c.event.defaultMinutes = (int) v;
            default -> throw err("Unbekannte Einstellung " + key + ".");
        }
        MarktConfigCheck.sanitize(c);
        return "Einstellung gespeichert.";
    }
}
