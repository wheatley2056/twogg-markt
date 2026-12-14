package de.twogg.markt.server;

import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.content.ModContent;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.Offer;
import de.twogg.markt.core.Plot;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Views;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * Verkaufstheke: Spieler verkaufen Ware aus den Kisten ihres Stands an andere Spieler. Der Käufer zahlt (Konto oder
 * bar), die Marktgebühr wird vernichtet, der Rest liegt in der Standkasse, bis der Besitzer sie leert.
 */
public final class ShopService {
    private ShopService() {}

    public static void open(ServerPlayer p, BlockPos pos) {
        if (!Send.canOpen(p)) return;
        Plot plot = MarktRuntime.data().plotAt(p.level().dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
        long now = MarktRuntime.now();
        if (plot == null) {
            p.sendOverlayMessage(Component.literal("Diese Theke steht in keinem Stand.").withStyle(ChatFormatting.RED));
            return;
        }
        if (!plot.active(now)) {
            p.sendOverlayMessage(Component.literal("Der Stand „" + plot.name + "“ ist gerade nicht vergeben.").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (MarktRuntime.config().event.onlyDuringEvent && !EventService.running() && !plot.member(p.getUUID().toString(), now)) {
            p.sendOverlayMessage(Component.literal("Die Stände verkaufen nur, solange der Weihnachtsmarkt geöffnet ist.").withStyle(ChatFormatting.GRAY));
            return;
        }
        Pay.settle(p);
        Sessions.open(p, "shop", pos, ModContent.COUNTER, plot.id);
        send(p, plot, "", false);
    }

    static void send(ServerPlayer p, Plot plot, String msg, boolean error) {
        MarktConfig c = MarktRuntime.config();
        long now = MarktRuntime.now();
        Views.View v = Send.base(p, "shop", msg, error);
        String me = p.getUUID().toString();
        v.stall = StallService.line(plot, me, now);
        v.owner = plot.isOwner(me, now);
        v.member = plot.member(me, now);
        v.title = plot.name;
        // Kein Öffnungszustand im Untertitel: der steht fest, solange das Fenster offen ist (Zustand in der Überschrift)
        v.subtitle = plot.ownerName.isEmpty() ? "" : "Stand von " + plot.ownerName;
        v.feePercent = c.shop.feePercent;
        v.maxPrice = MarketMath.tenths(c.shop.maxPrice);
        v.maxOffers = c.shop.maxOffers;
        v.counterPrice = MarketMath.priceTenths(c.shop.counterPrice, MarktRuntime.rate());
        v.event = EventAnzeige.info(p, false);
        var reg = p.level().registryAccess();
        List<Container> storage = Inv.storage((ServerLevel) p.level(), plot.box);
        for (Offer o : plot.offers) {
            ItemStack proto = Stacks.fromJson(reg, o.item);
            Views.OfferLine l = new Views.OfferLine();
            l.id = o.id;
            l.item = proto.isEmpty() ? "" : Stacks.preview(reg, proto);
            l.name = proto.isEmpty() ? o.name + " (unbekannt)" : proto.getHoverName().getString();
            l.count = o.count;
            l.price = o.price;
            l.sold = o.sold;
            l.stock = proto.isEmpty() ? 0 : Inv.count(storage, Inv.same(proto)) / Math.max(1, o.count);
            v.offers.add(l);
        }
        ItemStack hand = p.getMainHandItem();
        if (!hand.isEmpty() && v.member) {
            v.hand = Stacks.preview(reg, hand.copyWithCount(1));
            v.handName = hand.getHoverName().getString();
        }
        Send.send(p, v);
    }

    public static void handle(ServerPlayer p, Views.Action act) {
        if ("close".equals(act.a)) {
            Sessions.close(p, "shop", act.session);
            return;
        }
        Sessions.Session s = Sessions.check(p, "shop");
        Plot plot = s == null ? null : MarktRuntime.data().plots.get(s.plot());
        long now = MarktRuntime.now();
        if (plot == null || !plot.active(now)) {
            Sessions.close(p, "shop", 0);
            p.sendOverlayMessage(Component.literal("Du stehst nicht mehr an der Theke.").withStyle(ChatFormatting.RED));
            return;
        }
        if ("refresh".equals(act.a)) {
            if (!Sessions.tooSoon(p)) send(p, plot, "", false);
            return;
        }
        String me = p.getUUID().toString();
        boolean member = plot.member(me, now);
        MarktConfig c = MarktRuntime.config();
        // Seit 0.7.0.s1: Kauf und Kasse leeren höchstens alle 120 ms je Spieler
        if (("buy".equals(act.a) || "collect".equals(act.a)) && Sessions.actionTooSoon(p)) return;
        String[] r = switch (act.a) {
            case "buy" -> buy(p, plot, act.id, Math.max(1, Math.min(64, act.count)), act.cash, act.amount, act.value);
            case "offer_add" -> member ? offerAdd(p, plot, act, c) : fail(NOT_YOURS);
            case "offer_remove" -> member ? offerRemove(plot, act) : fail(NOT_YOURS);
            case "offer_edit" -> member ? offerEdit(plot, act, c) : fail(NOT_YOURS);
            case "vote" -> EventService.vote(p, plot.id);
            case "toggle" -> member ? toggle(p, plot) : fail(NOT_YOURS);
            case "collect" -> collect(p, plot, act, plot.isOwner(me, now));
            default -> ok("");
        };
        send(p, plot, r[0], r[1] != null);
    }

    private static final String NOT_YOURS = "Das ist nicht dein Stand.";

    /** @return {Meldung, null} */
    private static String[] ok(String msg) {
        return new String[]{msg, null};
    }

    /** @return {Meldung, Fehler} */
    private static String[] fail(String msg) {
        return new String[]{msg, msg};
    }

    /** Ware aus der Hand als Angebot. */
    private static String[] offerAdd(ServerPlayer p, Plot plot, Views.Action act, MarktConfig c) {
        ItemStack hand = p.getMainHandItem();
        long price = act.amount;
        int count = Math.max(1, Math.min(64 * 9, act.count));
        if (hand.isEmpty()) return fail("Nimm die Ware, die du verkaufen willst, in die Hand.");
        if (hand.is(ModContent.COUNTER_ITEM)) return fail("Die Theke selbst kannst du nicht anbieten.");
        if (plot.offers.size() >= c.shop.maxOffers) return fail("Mehr als " + c.shop.maxOffers + " Angebote gehen nicht.");
        if (price <= 0 || price > MarketMath.tenths(c.shop.maxPrice)) {
            return fail("Preis zwischen 0,1 und " + MarketMath.coins(MarketMath.tenths(c.shop.maxPrice)) + " eingeben.");
        }
        Offer o = new Offer();
        o.id = "o" + (plot.nextOffer++);
        o.item = Stacks.toJson(p.level().registryAccess(), hand.copyWithCount(1));
        o.name = hand.getHoverName().getString();
        o.count = count;
        o.price = price;
        plot.offers.add(o);
        MarktRuntime.markDirty();
        return ok("Angebot: " + count + "× " + o.name + " für " + MarktRuntime.fmt(price) + ". Ware in eine Kiste im Stand legen.");
    }

    private static String[] offerRemove(Plot plot, Views.Action act) {
        Offer o = plot.offer(act.id);
        if (o == null) return fail("Das Angebot gibt es nicht mehr.");
        plot.offers.remove(o);
        MarktRuntime.markDirty();
        return ok("Angebot entfernt.");
    }

    private static String[] offerEdit(Plot plot, Views.Action act, MarktConfig c) {
        Offer o = plot.offer(act.id);
        long price = act.amount;
        if (o == null) return fail("Das Angebot gibt es nicht mehr.");
        if (price <= 0 || price > MarketMath.tenths(c.shop.maxPrice)) return fail("Ungültiger Preis.");
        o.price = price;
        if (act.count > 0) o.count = Math.min(64 * 9, act.count);
        MarktRuntime.markDirty();
        return ok("Angebot geändert: " + o.count + "× für " + MarktRuntime.fmt(o.price) + ".");
    }

    private static String[] toggle(ServerPlayer p, Plot plot) {
        String msg = StallService.setOpen(plot, !plot.shopOpen, p);
        StallService.refreshOpen();
        return ok(msg);
    }

    /** Kasse leeren (nur der Besitzer): aufs Konto oder bar, sonst vorgemerkt. */
    private static String[] collect(ServerPlayer p, Plot plot, Views.Action act, boolean owner) {
        if (!owner) return fail("Nur der Besitzer leert die Kasse.");
        if (plot.till <= 0) return fail("Die Kasse ist leer.");
        long v = plot.till;
        plot.till = 0;
        MarktRuntime.markDirty();
        boolean cash = act.cash && MarktRuntime.config().stalls.allowCash;
        if (Pay.payout(p, v, cash, "markt:kasse", "Standkasse " + plot.name)) {
            return ok(MarktRuntime.fmt(v) + " aus der Kasse " + (cash ? "bar ausgezahlt." : "aufs Konto."));
        }
        return ok(MarktRuntime.fmt(v) + " aus der Kasse vorgemerkt.");
    }

    /** @return {Meldung, null = ok / sonst Fehler} */
    /**
     * @param shownPrice im Fenster angezeigter Preis je Kauf (Zehntel), 0 = unbekannt (ältere Clients)
     * @param shownCount im Fenster angezeigte Stückzahl je Kauf, 0 = unbekannt
     */
    private static String[] buy(ServerPlayer p, Plot plot, String offerId, int times, boolean cash, long shownPrice, double shownCount) {
        long now = MarktRuntime.now();
        if (!plot.shopOpen) return new String[]{"Stand geschlossen – hier kann gerade nichts gekauft werden.", "x"};
        if (plot.member(p.getUUID().toString(), now)) return new String[]{"Am eigenen Stand kaufst du nicht.", "x"};
        Offer o = plot.offer(offerId);
        if (o == null) return new String[]{"Das Angebot gibt es nicht mehr.", "x"};
        // Lockvogel: Angebot zwischen Anzeige und Kauf verteuert oder verkleinert → nicht kaufen (seit 0.5.2)
        if (MarketMath.offerWorse(shownPrice, shownCount, o.price, o.count)) {
            return new String[]{"Das Angebot hat sich geändert: jetzt " + o.count + "× für " + MarktRuntime.fmt(o.price) + ". Nichts gekauft.", "x"};
        }
        var reg = p.level().registryAccess();
        ItemStack proto = Stacks.fromJson(reg, o.item);
        if (proto.isEmpty()) return new String[]{"Diese Ware gibt es auf dem Server nicht mehr.", "x"};
        List<Container> storage = Inv.storage((ServerLevel) p.level(), plot.box);
        if (Inv.count(storage, Inv.same(proto)) < o.count * times) return new String[]{"So viel ist nicht mehr da.", "x"};
        // Seit 0.7.0.s1: nur so viel, wie ins Inventar passt – nichts fällt mehr bezahlt vor die Füße
        int wanted = times;
        times = de.twogg.markt.core.Fit.buys(Inv.room(p, proto), o.count, times);
        if (times <= 0) return new String[]{Inv.NO_ROOM, "x"};
        int need = o.count * times;
        long total = o.price * times;
        TxResult tx = Pay.charge(p, total, cash, "markt:stand", times + "× " + o.name + " bei " + plot.name);
        if (!tx.ok()) return new String[]{tx.message(), "x"};
        if (Inv.room(p, proto) < need) {
            // bar bezahlt: Wechselgeld belegt Plätze – Betrag zurück aufs Konto, nichts gekauft
            Pay.payout(p, total, false, "markt:stand", "Rückzahlung " + o.name + " bei " + plot.name + " (kein Platz im Inventar)");
            return new String[]{Inv.NO_ROOM, "x"};
        }
        for (ItemStack s : Inv.take(storage, Inv.same(proto), need)) Inv.give(p, s);
        long fee = MarketMath.fee(total, MarktRuntime.config().shop.feePercent);
        plot.till += total - fee;
        EventService.recordSale(p.getUUID().toString(), plot.owner, plot.ownerName, total);
        plot.salesTotal += total;
        o.sold += times;
        // Geld ist schon abgebucht und die Ware weg: Kasse sofort speichern (seit 0.7.1.s1), sonst fehlt sie nach einem Absturz
        MarktRuntime.saveSoon();
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        ServerPlayer op = p.level().getServer().getPlayerList().getPlayer(UUID.fromString(plot.owner));
        if (op != null && op != p) {
            op.sendOverlayMessage(Component.literal(p.getGameProfile().name() + " kauft " + need + "× " + o.name + " – "
                    + MarktRuntime.fmt(total - fee) + " in die Kasse").withStyle(ChatFormatting.GOLD));
        }
        return new String[]{"Gekauft: " + need + "× " + o.name + " für " + MarktRuntime.fmt(total) + "."
                + (times < wanted ? " Mehr passt nicht ins Inventar." : ""), null};
    }
}
