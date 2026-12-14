package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.content.ModContent;
import de.twogg.markt.core.Box;
import de.twogg.markt.core.Job;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.MarktData;
import de.twogg.markt.core.MarktDefaults;
import de.twogg.markt.core.MarktEvent;
import de.twogg.markt.core.Plot;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Views;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Set;

/**
 * Aktionen der Marktleitung aus dem Admin-Fenster und den Befehlen, nach Bereichen. {@link AdminService#run} fragt die
 * Bereiche der Reihe nach; jeder kennt nur seine eigenen Aktionsnamen und gibt für fremde {@code null} zurück. Daten
 * und Einstellungen kommen als Parameter, damit Unit-Tests eigene Objekte übergeben können.
 */
final class AdminAktionen {
    private AdminAktionen() {}

    /** Auswahl, Räumzonen und Stände anlegen, auflösen, räumen, zurücksetzen, sichern. */
    static String auswahl(ServerPlayer p, Views.Action act, String a, MarktData d, MarktConfig c) {
        switch (a) {
        case "sel_expand" -> {
            Selections.expand(p, Math.max(0, act.count), 0);
            return "Auswahl um " + act.count + " nach oben erweitert.";
        }
        case "sel_clear" -> {
            Selections.clear(p);
            return "Auswahl gelöscht.";
        }
        case "plot_create" -> {
            Plot plot = AdminService.createPlot(p, act.name, act.value, act.amount / 10.0);
            return "Stand „" + plot.name + "“ angelegt (" + plot.box.size() + ")" + (Snapshots.exists(plot.id) ? ", Leerzustand gesichert." : ".");
        }
        case "zone_create" -> {
            Selections.Sel s = Selections.get(p);
            if (s == null || !s.complete()) throw AdminService.err("Erst mit dem Marktplaner zwei Ecken setzen.");
            String name = act.name == null || act.name.isBlank() ? "Gasse " + (d.zones.size() + 1) : act.name.trim();
            String id = AdminService.uniqueId(MarketMath.slug(name), d.zones.keySet());
            MarktData.Zone z = new MarktData.Zone();
            z.id = id;
            z.name = name;
            z.box = s.box();
            d.zones.put(id, z);
            Selections.clear(p);
            return "Räumzone „" + name + "“ angelegt.";
        }
        case "zone_delete" -> {
            if (d.zones.remove(act.id == null ? "" : act.id) == null) throw AdminService.err("Diese Zone gibt es nicht.");
            return "Räumzone gelöscht.";
        }
        case "plot_delete" -> {
            Plot plot = AdminService.plot(act, d);
            if (plot.active(MarktRuntime.now())) StallAblauf.release(plot, "von der Marktleitung aufgelöst");
            Holograms.removePlot(plot);
            d.plots.remove(plot.id);
            Snapshots.delete(plot.id);
            return "Stand „" + plot.name + "“ gelöscht.";
        }
        case "plot_evict" -> {
            Plot plot = AdminService.plot(act, d);
            if (!plot.hasOwner()) throw AdminService.err("Der Stand ist nicht vergeben.");
            StallAblauf.release(plot, "von der Marktleitung geräumt");
            return "Stand „" + plot.name + "“ geräumt.";
        }
        case "plot_reset" -> {
            Plot plot = AdminService.plot(act, d);
            if (!Snapshots.exists(plot.id)) throw AdminService.err("Für diesen Stand gibt es keinen Leerzustand.");
            StallAblauf.stashGoods(plot);   // vergeben: Ware vorher ins Abholfach des Besitzers
            if (!Snapshots.restore(plot)) throw AdminService.err("Zurücksetzen fehlgeschlagen (siehe Log).");
            return "Stand „" + plot.name + "“ zurückgesetzt.";
        }
        case "plot_snapshot" -> {
            Plot plot = AdminService.plot(act, d);
            if (!Snapshots.take(plot)) throw AdminService.err("Sichern fehlgeschlagen (siehe Log).");
            return "Leerzustand von „" + plot.name + "“ neu gesichert.";
        }
            default -> { return null; }
        }
    }

    /** Einstellungen eines Stands: Art, Preise, Laufzeit, Name, Beschreibung, Verlängern, Hinreisen, Umriss. */
    static String stand(ServerPlayer p, Views.Action act, String a, MarktData d, MarktConfig c) {
        switch (a) {
        case "plot_mode" -> {
            Plot plot = AdminService.plot(act, d);
            Plot.Mode m;
            try {
                m = Plot.Mode.valueOf(act.text == null ? "" : act.text.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw AdminService.err("Unbekannte Art.");
            }
            plot.mode = m;
            return "„" + plot.name + "“: " + AdminService.modeName(m) + ".";
        }
        case "plot_rent" -> {
            Plot plot = AdminService.plot(act, d);
            if (act.value < 0) throw AdminService.err("Preis darf nicht negativ sein.");
            plot.rentPrice = act.value;
            return "Miete „" + plot.name + "“: " + AdminService.euro(act.value) + " pro " + c.stalls.periodName + ".";
        }
        case "plot_buy" -> {
            Plot plot = AdminService.plot(act, d);
            if (act.value < 0) throw AdminService.err("Preis darf nicht negativ sein.");
            plot.buyPrice = act.value;
            return "Kaufpreis „" + plot.name + "“: " + AdminService.euro(act.value) + ".";
        }
        case "plot_periods" -> {
            Plot plot = AdminService.plot(act, d);
            plot.maxPeriods = Math.max(1, Math.min(365, act.count));
            return "„" + plot.name + "“: höchstens " + MarktRuntime.periods(plot.maxPeriods) + " im Voraus.";
        }
        case "plot_name" -> {
            Plot plot = AdminService.plot(act, d);
            if (act.text == null || act.text.isBlank()) throw AdminService.err("Name eingeben.");
            plot.name = act.text.trim().length() > 32 ? act.text.trim().substring(0, 32) : act.text.trim();
            return "Umbenannt in „" + plot.name + "“.";
        }
        case "plot_note" -> {
            Plot plot = AdminService.plot(act, d);
            String n = act.text == null ? "" : act.text.trim();
            plot.note = n.length() > 60 ? n.substring(0, 60) : n;
            return "Beschreibung gespeichert.";
        }
        case "plot_extend" -> {
            Plot plot = AdminService.plot(act, d);
            if (!plot.hasOwner() || plot.bought) throw AdminService.err("Nur vermietete Stände.");
            plot.rentedUntil = MarketMath.extend(plot.rentedUntil, MarktRuntime.now(), Math.max(1, act.count), MarktRuntime.periodMs());
            return "„" + plot.name + "“ um " + MarktRuntime.periods(Math.max(1, act.count)) + " verlängert (kostenlos).";
        }
        case "plot_tp" -> {
            Plot plot = AdminService.plot(act, d);
            Identifier id = Identifier.tryParse(plot.box.dim);
            ServerLevel level = id == null ? null : p.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
            if (level == null) throw AdminService.err("Dimension nicht geladen.");
            p.teleportTo(level, plot.box.centerX(), plot.box.minY + 1, plot.box.centerZ(), Set.<Relative>of(), p.getYRot(), p.getXRot(), true);
            return "";
        }
        case "plot_show" -> {
            Plot plot = AdminService.plot(act, d);
            Outlines.show(p, plot.id, 15_000);
            return "";
        }
            default -> { return null; }
        }
    }

    /** Ankauf des Markts und Auftragsbrett. */
    static String ankauf(ServerPlayer p, Views.Action act, String a, MarktData d, MarktConfig c) {
        switch (a) {
        case "buyer_add" -> {
            ItemStack hand = p.getMainHandItem();
            if (hand.isEmpty()) throw AdminService.err("Das Item, das der Markt kaufen soll, in die Hand nehmen.");
            String id = Stacks.id(hand);
            if (c.buyerItem(id) != null) throw AdminService.err("Das kauft der Markt schon.");
            if (act.value <= 0) throw AdminService.err("Preis in Coins eingeben.");
            c.buyer.items.add(new MarktConfig.BuyerItem(id, "", Math.max(1, act.count), act.value, 64, 32));
            MarktRuntime.saveConfig();
            return "Ankauf: " + Math.max(1, act.count) + "× " + hand.getHoverName().getString() + " für " + act.value + " Coins.";
        }
        case "buyer_edit" -> {
            MarktConfig.BuyerItem bi = c.buyerItem(act.id == null ? "" : act.id);
            if (bi == null) throw AdminService.err("Unbekannter Ankaufsposten.");
            if (act.value > 0) bi.price = act.value;
            if (act.count > 0) bi.bundle = act.count;
            if (act.amount > 0) bi.demand = (int) act.amount;
            MarktRuntime.saveConfig();
            return "Ankauf " + bi.item + ": " + bi.bundle + " Stück für " + bi.price + " Coins, Bedarf " + bi.demand + ".";
        }
        case "buyer_remove" -> {
            if (!c.buyer.items.removeIf(i -> i.item.equals(act.id))) throw AdminService.err("Unbekannter Ankaufsposten.");
            MarktRuntime.saveConfig();
            return "Ankaufsposten entfernt.";
        }
        case "jobs_reroll" -> {
            BoardService.reroll();
            // seit 0.6.0 ist der Pool anfangs leer (keine Beispielaufträge)
            return c.jobs.pool.isEmpty() ? "Der Auftrags-Pool ist leer (jobs.pool in config/twogg-markt/markt.json) – keine Marktaufträge."
                    : "Neue Marktaufträge ausgehängt.";
        }
        case "job_remove" -> {
            Job j = d.job(act.id == null ? "" : act.id);
            if (j == null) throw AdminService.err("Diesen Auftrag gibt es nicht.");
            d.jobs.remove(j);
            if (!j.system && j.remaining() > 0) Pay.later(j.poster, j.posterName, j.reward * j.remaining(), "Auftrag entfernt: " + j.title);
            return "Auftrag entfernt" + (j.system ? "." : ", Belohnung geht an " + j.posterName + " zurück.");
        }
            default -> { return null; }
        }
    }

    /** Weihnachtsmarkt-Event, Einstellungen, Gelände, Bestenliste. */
    static String event(ServerPlayer p, Views.Action act, String a, MarktData d, MarktConfig c) {
        switch (a) {
        case "atmos" -> {
            c.event.atmosPreset = act.text == null ? "" : act.text.trim();
            MarktRuntime.saveConfig();
            return c.event.atmosPreset.isEmpty() ? "Atmos-Stimmung aus." : "Atmos-Preset „" + c.event.atmosPreset + "“ gespeichert.";
        }
        case "setting" -> {
            String r = AdminService.setting(c, act.id == null ? "" : act.id, act.value, act.flag);
            MarktRuntime.saveConfig();
            return r;
        }
        case "event_start" -> {
            if (d.event.running()) throw AdminService.err("Der Markt ist schon geöffnet.");
            int min = act.count > 0 ? act.count : c.event.defaultMinutes;
            return EventService.start(MarktRuntime.now() + min * MarketMath.MINUTE, null, p);
        }
        case "event_stop" -> {
            if (!EventService.running()) throw AdminService.err("Der Markt ist nicht geöffnet.");
            EventService.finale();
            return "Siegerehrung läuft – danach schließt der Markt.";
        }
        case "event_abort" -> {
            if (d.event.phase == MarktEvent.Phase.CLOSED) throw AdminService.err("Es läuft kein Event.");
            EventService.abort();
            return "Event abgebrochen, Lose und Wichtelgeschenke gehen zurück.";
        }
        case "area_set" -> {
            Selections.Sel s = Selections.get(p);
            if (s == null || !s.complete()) throw AdminService.err("Erst mit dem Marktplaner zwei Ecken setzen.");
            d.area = s.box();
            Selections.clear(p);
            return "Marktgelände gesetzt (" + d.area.size() + "). Musik und Stimmung gelten dort.";
        }
        case "area_clear" -> {
            d.area = null;
            return "Marktgelände entfernt – Musik und Stimmung gelten jetzt überall.";
        }
        case "leaderboard_here" -> {
            Holograms.removeLeaderboard();
            var bp = p.blockPosition().above(2);
            d.leaderboard = Box.of(p.level().dimension().identifier().toString(), bp.getX(), bp.getY(), bp.getZ(), bp.getX(), bp.getY(), bp.getZ());
            Holograms.tick();
            return "Bestenliste-Tafel über dir aufgestellt.";
        }
        case "leaderboard_remove" -> {
            Holograms.removeLeaderboard();
            return "Bestenliste-Tafel entfernt.";
        }
            default -> { return null; }
        }
    }

    /** Adventskalender: Geschenk, Coins, Text, Vorlage, geöffnete Türchen. */
    static String advent(ServerPlayer p, Views.Action act, String a, MarktData d, MarktConfig c) {
        switch (a) {
        case "advent_item" -> {
            ItemStack hand = p.getMainHandItem();
            if (hand.isEmpty()) throw AdminService.err("Das Geschenk für das Türchen in die Hand nehmen.");
            if (hand.is(ModContent.PLANNER)) throw AdminService.err("Den Marktplaner lieber nicht verschenken.");
            MarktConfig.AdventDay door = c.adventOrCreate(AdminService.day(act));
            door.stack = Stacks.toJson(p.level().registryAccess(), hand.copy());
            if (door.stack == null) throw AdminService.err("Dieses Item lässt sich nicht speichern.");
            door.item = Stacks.id(hand);
            door.count = hand.getCount();
            MarktRuntime.saveConfig();
            return "Türchen " + door.day + ": " + hand.getCount() + "× " + hand.getHoverName().getString() + " (mit allen Daten).";
        }
        case "advent_clear" -> {
            MarktConfig.AdventDay door = c.adventOrCreate(AdminService.day(act));
            door.stack = null;
            door.item = "";
            door.count = 0;
            MarktRuntime.saveConfig();
            return "Türchen " + door.day + ": kein Item mehr" + (door.coins > 0 ? ", nur " + door.coins + " Coins." : " – und keine Coins (leer).");
        }
        case "advent_coins" -> {
            if (!Double.isFinite(act.value) || act.value < 0 || act.value > 10_000) throw AdminService.err("Coins von 0 bis 10 000.");
            MarktConfig.AdventDay door = c.adventOrCreate(AdminService.day(act));
            door.coins = MarketMath.tenths(act.value) / 10.0;
            MarktRuntime.saveConfig();
            return "Türchen " + door.day + ": " + door.coins + " Coins.";
        }
        case "advent_text" -> {
            MarktConfig.AdventDay door = c.adventOrCreate(AdminService.day(act));
            String t = act.text == null ? "" : act.text.trim();
            door.text = t.equals("-") ? "" : t.length() > 60 ? t.substring(0, 60) : t;
            MarktRuntime.saveConfig();
            return "Türchen " + door.day + ": " + (door.text.isEmpty() ? "ohne Text." : "Text „" + door.text + "“.");
        }
        case "advent_default" -> {
            int day = act.count;
            if (day < 0 || day > 24) throw AdminService.err("Türchen 1 bis 24 (0 = alle).");
            MarktDefaults.resetAdvent(c, day);
            MarktRuntime.saveConfig();
            return day == 0 ? "Alle 24 Türchen auf die Vorlage zurückgesetzt." : "Türchen " + day + " auf die Vorlage zurückgesetzt.";
        }
        case "advent_reopen" -> {
            // Geöffnete Türchen vergessen: name = Spieler (online) oder leer = alle
            String who = act.name == null ? "" : act.name.trim();
            if (who.isEmpty()) {
                int n = d.advent.size();
                d.advent.clear();
                return "Geöffnete Türchen aller Spieler zurückgesetzt (" + n + " Spieler) – das heutige Türchen geht wieder auf.";
            }
            ServerPlayer t = p.level().getServer().getPlayerList().getPlayerByName(who);
            if (t == null) throw AdminService.err("Spieler " + who + " ist nicht online.");
            d.advent.remove(t.getUUID().toString());
            return "Geöffnete Türchen von " + t.getGameProfile().name() + " zurückgesetzt.";
        }
            default -> { return null; }
        }
    }
}
