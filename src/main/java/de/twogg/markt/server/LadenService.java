package de.twogg.markt.server;

import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.Laden;
import de.twogg.markt.core.MarktData;
import de.twogg.markt.core.Offer;
import de.twogg.markt.core.Restock;
import de.twogg.markt.core.StockMath;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Views;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Server-Laden (seit 0.4.0): feste Preise (ohne Bestand) und Waren mit Lager (seit 0.5.0), Verkauf und Ankauf. Brandts
 * Lager pflegt {@link LagerService} aus der Config (seit 0.6.0, nur Waren mit Bestand). Kein Block: Geöffnet wird per
 * {@code /markt laden oeffnen <id> <spieler>} (Storyteller-NPC, Befehlsblock …); das Fenster gilt, solange der Spieler
 * höchstens 8 Blöcke von der Stelle entfernt bleibt, an der es aufging.
 */
public final class LadenService {
    private LadenService() {}

    public static final String SCREEN = "laden";

    /** @return Fehlermeldung oder {@code null} */
    public static String open(ServerPlayer p, String id) {
        return open(p, id, "");
    }

    /**
     * Laden öffnen; {@code page} wählt in Brandts Fenster den Reiter ({@code werkstatt}, {@code zeit}, {@code tierheim},
     * seit 0.7.0; leer = Kaufen). @return Fehlermeldung oder {@code null}
     */
    public static String open(ServerPlayer p, String id, String page) {
        Laden l = MarktRuntime.data().laeden.get(id);
        if (l == null) return "Unbekannter Laden: " + id;
        if (!Send.canOpen(p)) return "Dem Spieler fehlt die Mod TwoGG Markt.";
        if (!l.open) {
            p.sendOverlayMessage(Component.literal(l.name + " hat gerade geschlossen.").withStyle(ChatFormatting.GRAY));
            return null;
        }
        Pay.settle(p);
        Sessions.open(p, SCREEN, p.blockPosition(), null, l.id);
        if (LagerService.isLager(l)) {
            // Brandts Werkstatt (seit 0.6.1.s1) und Tierheim: wer bei Brandt im Laden steht, ist „bei Brandt“
            WerkstattService.atNpc(p);
        }
        send(p, l, "", false, page);
        // alte Clients ohne Reiter: Hinweis auf fertige Teile im Chat (das Fenster zeigt sie im Reiter „Werkstatt“)
        if (LagerService.isLager(l) && !BrandtService.hasWindow(p)) WerkstattService.hint(p);
        return null;
    }

    static String dailyKey(Laden l, Laden.Buy b) {
        return "laden:" + l.id + ":" + b.id;
    }

    static void send(ServerPlayer p, Laden l, String msg, boolean error) {
        send(p, l, msg, error, "");
    }

    static void send(ServerPlayer p, Laden l, String msg, boolean error, String page) {
        Views.View v = Send.base(p, SCREEN, msg, error);
        v.page = page == null ? "" : page;
        v.title = l.name;
        v.subtitle = l.waren.isEmpty() ? l.subtitle
                : (l.subtitle.isBlank() ? "" : l.subtitle + " · ") + "Nachschub " + LagerService.when(l);
        v.payCash = MarktRuntime.config().buyer.payCash;
        var reg = p.level().registryAccess();
        for (Offer o : l.sells) {
            ItemStack proto = Stacks.fromJson(reg, o.item);
            Views.OfferLine line = new Views.OfferLine();
            line.id = o.id;
            line.item = proto.isEmpty() ? "" : Stacks.toString(reg, proto);
            line.name = proto.isEmpty() ? o.name + " (unbekannt)" : o.name;
            line.count = o.count;
            line.price = o.price;
            line.sold = o.sold;
            line.stock = proto.isEmpty() ? 0 : -1; // -1 = unbegrenzt
            v.offers.add(line);
        }
        for (Laden.Ware w : l.waren) {
            ItemStack proto = Stacks.fromJson(reg, w.item);
            if (proto.isEmpty()) continue;
            Views.OfferLine line = new Views.OfferLine();
            line.id = w.id;
            line.item = Stacks.toString(reg, proto);
            line.name = w.name;
            line.count = w.unit;
            line.price = StockMath.nextSellPrice(w.base, w.stock, w.target, w.capacity, w.unit);
            line.stock = (int) Math.min(Integer.MAX_VALUE, w.stock / Math.max(1, w.unit));
            line.sold = w.sold;
            line.note = stockNote(w);
            v.offers.add(line);
        }
        MarktData.Daily daily = MarktRuntime.data().daily(p.getUUID().toString());
        for (Laden.Ware w : l.waren) {
            // Waren ohne Ankauf (eigener spread 0, seit 0.7.0.s1) stehen nur unter „Kaufen“
            if (!l.buysBack(w)) continue;
            ItemStack proto = Stacks.fromJson(reg, w.item);
            if (proto.isEmpty()) continue;
            double spread = l.spreadOf(w);
            long limit = l.buyLimit(w);
            Views.BuyerLine line = new Views.BuyerLine();
            line.id = w.id;
            line.item = Stacks.toString(reg, proto);
            line.name = w.name;
            line.bundle = w.unit;
            line.price = StockMath.nextBuyPrice(w.base, w.stock, w.target, w.capacity, spread, w.unit);
            line.basePrice = (long) Math.floor(w.base * spread);
            line.have = Inv.count(p, matcher(proto)) / Math.max(1, w.unit);
            // Seit 0.7.0.s1 (lager.buybackToTarget): nur bis zum Wochenbestand, nicht bis zum Lagerplatz
            line.left = StockMath.room(w.stock, limit, w.unit);
            line.note = line.left <= 0 ? "Lager voll – nimmt nichts mehr an" : "noch Platz für " + line.left + " · " + stockNote(w);
            v.buyerItems.add(line);
        }
        for (Laden.Buy b : l.buys) {
            ItemStack proto = Stacks.fromJson(reg, b.item);
            if (proto.isEmpty()) continue;
            Views.BuyerLine line = new Views.BuyerLine();
            line.id = b.id;
            line.item = Stacks.toString(reg, proto);
            line.name = b.name;
            line.bundle = b.count;
            line.price = b.price;
            line.basePrice = b.price;
            line.have = Inv.count(p, Inv.item(proto.getItem())) / Math.max(1, b.count);
            line.left = b.dailyLimit <= 0 ? -1 : Math.max(0, b.dailyLimit - daily.bought.getOrDefault(dailyKey(l, b), 0));
            v.buyerItems.add(line);
        }
        // Brandts Zusatzreiter (seit 0.7.0), nur für Clients, die sie zeigen können
        if (LagerService.isLager(l) && BrandtService.hasWindow(p)) v.brandt = BrandtService.info(p);
        Send.send(p, v);
    }

    public static void handle(ServerPlayer p, Views.Action act) {
        if ("close".equals(act.a)) {
            Sessions.close(p, SCREEN, act.session);
            return;
        }
        Sessions.Session s = Sessions.check(p, SCREEN);
        Laden l = s == null ? null : MarktRuntime.data().laeden.get(s.plot());
        if (l == null || !l.open) {
            Sessions.close(p, SCREEN, 0);
            p.sendOverlayMessage(Component.literal("Du stehst nicht mehr am Laden.").withStyle(ChatFormatting.RED));
            return;
        }
        if (LagerService.isLager(l) && BrandtService.handle(p, l, act)) return;
        switch (act.a) {
            case "refresh" -> {
                if (!Sessions.tooSoon(p)) send(p, l, "", false);
            }
            case "buy" -> {
                if (Sessions.actionTooSoon(p)) return;
                String[] r = l.ware(act.id) != null ? buyWare(p, l, l.ware(act.id), Math.max(1, Math.min(64, act.count)), act.cash)
                        : buy(p, l, act.id, Math.max(1, Math.min(64, act.count)), act.cash);
                send(p, l, r[0], r[1] != null);
            }
            case "sell" -> {
                if (Sessions.actionTooSoon(p)) return;
                String[] r = l.ware(act.id) != null ? sellWare(p, l, l.ware(act.id), act.flag) : sell(p, l, act.id, act.flag);
                send(p, l, r[0], r[1] != null);
            }
            default -> { }
        }
    }

    /** @return {Meldung, null = ok / sonst Fehler} */
    static String[] buy(ServerPlayer p, Laden l, String offerId, int times, boolean cash) {
        Offer o = l.sell(offerId);
        if (o == null) return new String[]{"Das Angebot gibt es nicht mehr.", "x"};
        var reg = p.level().registryAccess();
        ItemStack proto = Stacks.fromJson(reg, o.item);
        if (proto.isEmpty()) return new String[]{"Diese Ware gibt es auf dem Server nicht mehr.", "x"};
        // Seit 0.7.0.s1: nur so viel, wie ins Inventar passt – nichts fällt mehr bezahlt vor die Füße
        int wanted = times;
        times = de.twogg.markt.core.Fit.buys(Inv.room(p, proto), o.count, times);
        if (times <= 0) return new String[]{Inv.NO_ROOM, "x"};
        long total = o.price * times;
        TxResult tx = Pay.charge(p, total, cash, "markt:laden", times + "× " + o.name + " bei " + l.name);
        if (!tx.ok()) return new String[]{tx.message(), "x"};
        if (!stillFits(p, proto, o.count * times, total, "Rückzahlung " + o.name + " bei " + l.name)) return new String[]{Inv.NO_ROOM, "x"};
        int left = o.count * times;
        int max = Math.max(1, proto.getMaxStackSize());
        while (left > 0) {
            int n = Math.min(max, left);
            Inv.give(p, proto.copyWithCount(n));
            left -= n;
        }
        o.sold += times;
        MarktRuntime.markDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        return new String[]{"Gekauft: " + (o.count * times) + "× " + o.name + " für " + MarktRuntime.fmt(total) + "."
                + (times < wanted ? " Mehr passt nicht ins Inventar." : ""), null};
    }

    static String[] sell(ServerPlayer p, Laden l, String buyId, boolean all) {
        Laden.Buy b = l.buy(buyId);
        if (b == null) return new String[]{"Das kauft " + l.name + " nicht an.", "x"};
        ItemStack proto = Stacks.fromJson(p.level().registryAccess(), b.item);
        if (proto.isEmpty()) return new String[]{"Diese Ware gibt es auf dem Server nicht mehr.", "x"};
        int bundle = Math.max(1, b.count);
        int have = Inv.count(p, Inv.item(proto.getItem())) / bundle;
        if (have <= 0) return new String[]{"Du hast nicht genug dabei (" + bundle + " Stück pro Ankauf).", "x"};
        MarktData.Daily daily = MarktRuntime.data().daily(p.getUUID().toString());
        int n = all ? have : 1;
        if (b.dailyLimit > 0) n = Math.min(n, b.dailyLimit - daily.bought.getOrDefault(dailyKey(l, b), 0));
        if (n <= 0) return new String[]{"Für heute nimmt " + l.name + " davon nichts mehr an.", "x"};
        Inv.take(p, Inv.item(proto.getItem()), n * bundle);
        daily.bought.merge(dailyKey(l, b), n, Integer::sum);
        b.bought += n;
        long total = b.price * n;
        MarktRuntime.markDirty();
        Pay.payout(p, total, MarktRuntime.config().buyer.payCash, "markt:laden", "Ankauf " + (n * bundle) + "× " + b.name + " bei " + l.name);
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 1.2f);
        return new String[]{(n * bundle) + "× " + b.name + " verkauft: " + MarktRuntime.fmt(total)
                + (MarktRuntime.config().buyer.payCash ? " bar." : " aufs Konto."), null};
    }

    // ------------------------------------------------------------------ Waren mit Lager (seit 0.5.0)

    /**
     * Items mit Daten (Verzauberung …) müssen genau passen, einfache Items nur nach Art. Amboss-Reparaturkosten zählen
     * seit 0.7.0.s1 nicht (am Amboss kombinierte Bücher).
     */
    public static java.util.function.Predicate<ItemStack> matcher(ItemStack proto) {
        return proto.getComponentsPatch().isEmpty() ? Inv.item(proto.getItem()) : Inv.sameIgnoringRepairCost(proto);
    }

    static String stockNote(Laden.Ware w) {
        double fill = w.capacity <= 0 ? 0 : (double) w.stock / w.capacity;
        String level = w.stock <= 0 ? "ausverkauft" : fill < 0.2 ? "knapp" : fill < 0.45 ? "wenig" : fill <= 0.55 ? "normal" : fill < 0.85 ? "gut gefüllt" : "voll";
        return "Lager " + level;
    }

    static String[] buyWare(ServerPlayer p, Laden l, Laden.Ware w, int times, boolean cash) {
        var reg = p.level().registryAccess();
        ItemStack proto = Stacks.fromJson(reg, w.item);
        if (proto.isEmpty()) return new String[]{"Diese Ware gibt es auf dem Server nicht mehr.", "x"};
        int unit = Math.max(1, w.unit);
        times = StockMath.sellable(w.stock, unit, times);
        if (times <= 0) return new String[]{w.name + " ist ausverkauft – nächste Lieferung abwarten.", "x"};
        // Seit 0.7.0.s1: nur so viel, wie ins Inventar passt
        int wanted = times;
        times = de.twogg.markt.core.Fit.buys(Inv.room(p, proto), unit, times);
        if (times <= 0) return new String[]{Inv.NO_ROOM, "x"};
        long total = StockMath.sellTotal(w.base, w.stock, w.target, w.capacity, unit, times);
        TxResult tx = Pay.charge(p, total, cash, "markt:laden", (times * unit) + "× " + w.name + " bei " + l.name);
        if (!tx.ok()) return new String[]{tx.message(), "x"};
        if (!stillFits(p, proto, unit * times, total, "Rückzahlung " + w.name + " bei " + l.name)) return new String[]{Inv.NO_ROOM, "x"};
        int left = unit * times;
        int max = Math.max(1, proto.getMaxStackSize());
        while (left > 0) {
            int n = Math.min(max, left);
            Inv.give(p, proto.copyWithCount(n));
            left -= n;
        }
        w.stock -= (long) unit * times;
        w.sold += (long) unit * times;
        MarktRuntime.markDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        return new String[]{"Gekauft: " + (unit * times) + "× " + w.name + " für " + MarktRuntime.fmt(total) + "."
                + (times < wanted ? " Mehr passt nicht ins Inventar." : ""), null};
    }

    static String[] sellWare(ServerPlayer p, Laden l, Laden.Ware w, boolean all) {
        ItemStack proto = Stacks.fromJson(p.level().registryAccess(), w.item);
        if (proto.isEmpty()) return new String[]{"Diese Ware gibt es auf dem Server nicht mehr.", "x"};
        // Seit 0.7.0.s1: Waren mit eigenem spread 0 kauft der Laden nicht an
        if (!l.buysBack(w)) return new String[]{w.name + " kauft " + l.name + " nicht an.", "x"};
        double spread = l.spreadOf(w);
        long limit = l.buyLimit(w);
        int unit = Math.max(1, w.unit);
        int have = Inv.count(p, matcher(proto)) / unit;
        if (have <= 0) return new String[]{"Du hast nicht genug dabei (" + unit + " Stück pro Verkauf).", "x"};
        int space = StockMath.room(w.stock, limit, unit);
        if (space <= 0) return new String[]{"Das Lager für " + w.name + " ist voll.", "x"};
        // nur so viele, wie bis zum Soll (bzw. Lagerplatz) passen und noch etwas einbringen; jede Einheit zum Bestand
        // nach dem Einlagern
        int paid = StockMath.buyable(w.base, w.stock, w.target, w.capacity, limit, spread, unit, all ? have : 1);
        long total = StockMath.buyTotal(w.base, w.stock, w.target, w.capacity, spread, unit, paid);
        if (paid <= 0) return new String[]{"Für " + w.name + " zahlt " + l.name + " gerade nichts.", "x"};
        Inv.take(p, matcher(proto), paid * unit);
        w.stock += (long) paid * unit;
        w.bought += (long) paid * unit;
        MarktRuntime.markDirty();
        Pay.payout(p, total, MarktRuntime.config().buyer.payCash, "markt:laden", "Ankauf " + (paid * unit) + "× " + w.name + " bei " + l.name);
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 1.2f);
        return new String[]{(paid * unit) + "× " + w.name + " verkauft: " + MarktRuntime.fmt(total)
                + (MarktRuntime.config().buyer.payCash ? " bar." : " aufs Konto.") + (paid < (all ? have : 1) ? " Mehr nimmt das Lager nicht." : ""), null};
    }

    /**
     * Nach dem Bezahlen noch einmal prüfen, ob die Ware passt (bar bezahlt kann Wechselgeld Plätze belegen). Passt sie
     * nicht mehr, geht der Betrag aufs Konto zurück. @return {@code true} = passt, Ware ausgeben
     */
    static boolean stillFits(ServerPlayer p, ItemStack proto, int need, long paid, String reason) {
        if (Inv.room(p, proto) >= need) return true;
        Pay.payout(p, paid, false, "markt:laden", reason + " (kein Platz im Inventar)");
        return false;
    }

    /** Letzter planmäßiger Liefertermin ≤ {@code now} (ms), in der Zeitzone des Ladens (Sommer-/Winterzeit, seit 0.6.0 in {@link Restock}). */
    static long lastSlot(Laden l, long now) {
        return Restock.lastSlot(now, LagerService.day(l), LagerService.time(l), Restock.zone(l.zone));
    }

    /** Fällige Lieferungen ausführen (alle 5 s). War der Server über den Termin aus, kommt sie einmal beim Start. */
    public static void deliveries() {
        long now = System.currentTimeMillis();
        for (Laden l : MarktRuntime.data().laeden.values()) {
            if (l.waren.isEmpty()) continue;
            long slot = lastSlot(l, now);
            if (l.lastDelivery < slot) {
                deliver(l);
                l.lastDelivery = slot;
                MarktRuntime.markDirty();
                de.twogg.markt.TwoggMarkt.LOGGER.info("Nachschub für {}: alle Waren bis zum Soll aufgefüllt", l.name);
            }
        }
    }

    /**
     * Lieferung: jede Ware bis zum Soll auffüllen (nicht obendrauf). Überschuss geht nur mit {@link Laden#trimSurplus}
     * zurück (Standard für ältere Läden; Brandts Lager behält ihn, seit 0.6.0).
     */
    public static void deliver(Laden l) {
        for (Laden.Ware w : l.waren) w.stock = Restock.restock(w.stock, w.target, w.capacity, l.trimSurplus);
        MarktRuntime.markDirty();
    }
}
