package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.Uuids;
import de.twogg.markt.core.Werkstatt;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static de.twogg.markt.server.WerkstattService.cfg;

/** Verwaltung von Brandts Werkstatt für die Marktleitung ({@code /markt werkstatt admin …}). */
public final class WerkstattAdmin {
    private WerkstattAdmin() {}

    /** UUID zu einem Namen: online zuerst, sonst aus den Werkstatt-Konten. */
    static UUID resolve(String name) {
        ServerPlayer online = MarktRuntime.online(name);
        return online != null ? online.getUUID() : Uuids.byName(MarktRuntime.data().werkstatt, k -> k.name, name);
    }

    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Werkstatt.Kunde k : MarktRuntime.data().werkstatt.values()) if (!k.name.isBlank()) out.add(k.name);
        return out;
    }

    /** {@code /markt werkstatt admin liste}: alle offenen Aufträge und Marken. */
    public static List<Component> adminList() {
        List<Component> out = new ArrayList<>();
        long now = MarktRuntime.now();
        int orders = 0;
        for (Werkstatt.Kunde k : MarktRuntime.data().werkstatt.values()) {
            if (k.auftraege.isEmpty() && k.marken <= 0) continue;
            MutableComponent head = Component.literal(k.name + ": " + k.auftraege.size() + " Aufträge · " + k.marken + " Marken ").withStyle(ChatFormatting.GOLD);
            if (!k.auftraege.isEmpty()) {
                head.append(WerkstattTexte.button("fertig", "/markt werkstatt admin fertig " + k.name, "Alle Aufträge sofort fertig", ChatFormatting.GREEN)).append(" ")
                        .append(WerkstattTexte.button("zurückgeben", "/markt werkstatt admin zurueckgeben " + k.name,
                                "Unrepariert zurück, Gebühr/Marke erstatten", ChatFormatting.RED));
            }
            out.add(head);
            for (Werkstatt.Auftrag a : k.auftraege) {
                orders++;
                out.add(Component.literal("  " + a.id + " ").withStyle(ChatFormatting.DARK_GRAY).append(WerkstattTexte.line(a, now)));
            }
        }
        out.addFirst(Component.literal("Brandts Werkstatt: " + orders + " offene Aufträge" + (cfg().enabled ? "" : " (abgeschaltet)")));
        return out;
    }

    /** Alle Aufträge eines Spielers sofort fertig. @return Meldung */
    public static String adminFinish(String name) {
        UUID id = resolve(name);
        Werkstatt.Kunde k = id == null ? null : WerkstattService.find(id);
        if (k == null || k.auftraege.isEmpty()) return name + " hat keine Aufträge in der Werkstatt.";
        long now = MarktRuntime.now();
        int n = 0;
        for (Werkstatt.Auftrag a : k.auftraege) {
            if (!a.ready(now)) {
                a.readyAt = now;
                a.notified = false;
                n++;
            }
        }
        MarktRuntime.saveSoon();
        return n + " Auftrag/Aufträge von " + k.name + " sofort fertig (Meldung im nächsten Takt).";
    }

    /**
     * Alle Aufträge eines Spielers abbrechen: Teile unrepariert zurück (online und mit Platz sofort ins Inventar, sonst zum
     * Abholen), Gebühr aufs Konto (offline: beim nächsten Login), Marken zurück. @return Meldung
     */
    public static String adminReturn(String name) {
        UUID id = resolve(name);
        Werkstatt.Kunde k = id == null ? null : WerkstattService.find(id);
        if (k == null || k.auftraege.isEmpty()) return name + " hat keine Aufträge in der Werkstatt.";
        var server = MarktRuntime.server();
        ServerPlayer p = server == null ? null : server.getPlayerList().getPlayer(id);
        long now = MarktRuntime.now();
        long refund = 0;
        int tokens = 0, n = 0;
        for (Werkstatt.Auftrag a : k.auftraege) {
            if (a.returned) continue;
            refund += a.fee;
            if (a.marke) tokens++;
            a.fee = 0;
            a.marke = false;
            a.returned = true;
            a.readyAt = Math.min(a.readyAt, now);
            a.notified = false;
            n++;
        }
        k.marken += tokens;
        if (refund > 0) {
            if (p != null) Pay.payout(p, refund, false, "markt:werkstatt", "Werkstatt: Gebühr erstattet");
            else Pay.later(id.toString(), k.name, refund, "Werkstatt: Gebühr erstattet");
        }
        MarktRuntime.save();
        int direct = 0;
        if (p != null) {
            List<Werkstatt.Auftrag> done = new ArrayList<>();
            for (Werkstatt.Auftrag a : k.auftraege) {
                ItemStack s = WerkstattTexte.stack(a);
                if (s.isEmpty() || p.getInventory().getFreeSlot() < 0) continue;
                ItemStack give = s.copy();
                if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
                done.add(a);
            }
            direct = done.size();
            if (direct > 0) {
                k.auftraege.removeAll(done);
                WerkstattService.persist(p);
            }
            WerkstattService.NPC.say(p, Component.literal("Die Marktleitung hat deine Werkstatt-Aufträge zurückgezogen" + (direct > 0 ? " – " + direct + " Teil(e) liegen wieder in deinem Inventar" : "")
                    + (k.auftraege.isEmpty() ? "." : ", der Rest liegt " + WerkstattTexte.place() + " zum Abholen bereit.")
                    + (refund > 0 ? " Gebühr " + WerkstattService.fmt(refund) + " erstattet." : "") + (tokens > 0 ? " " + tokens + " Werkstattmarke(n) zurück." : ""))
                    .withStyle(ChatFormatting.YELLOW));
        }
        return n + " Auftrag/Aufträge von " + k.name + " zurückgegeben (" + direct + " direkt ins Inventar), erstattet " + WerkstattService.fmt(refund)
                + (tokens > 0 ? " und " + tokens + " Marke(n)" : "") + ".";
    }

    /** Marken eines Spielers setzen. @return Meldung */
    public static String adminTokens(String name, int count) {
        UUID id = resolve(name);
        if (id == null) return "Unbekannter Spieler: " + name + " (muss online sein oder schon in der Werkstatt gewesen).";
        Werkstatt.Kunde k = WerkstattService.kunde(id, null);
        if (k.name.isBlank()) k.name = name;
        k.marken = Math.max(0, count);
        MarktRuntime.saveSoon();
        return k.name + " hat jetzt " + k.marken + " Werkstattmarke(n).";
    }
}
