package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Uuids;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static de.twogg.markt.server.TierheimService.cfg;

/** Verwaltung des Tierheims für die Marktleitung ({@code /markt tierheim admin …}). */
public final class TierheimAdmin {
    private TierheimAdmin() {}

    static UUID resolve(String name) {
        ServerPlayer online = MarktRuntime.online(name);
        return online != null ? online.getUUID() : Uuids.byName(MarktRuntime.data().tierheim, h -> h.name, name);
    }

    public static List<String> names() {
        List<String> out = new ArrayList<>();
        for (Tierheim.Halter h : MarktRuntime.data().tierheim.values()) if (!h.name.isBlank()) out.add(h.name);
        return out;
    }

    /** {@code /markt tierheim admin liste [name]}. */
    public static List<Component> adminList(String name) {
        List<Component> out = new ArrayList<>();
        String wk = TierheimService.week();
        int pets = 0;
        for (Map.Entry<String, Tierheim.Halter> e : MarktRuntime.data().tierheim.entrySet()) {
            Tierheim.Halter h = e.getValue();
            if (name != null && !h.name.equalsIgnoreCase(name)) continue;
            if (name == null && h.tiere.isEmpty() && h.adoptedIn(wk) == 0) continue;
            MutableComponent head = Component.literal(h.name + ": " + h.tiere.size() + "/" + cfg().maxPets + " Haustiere · diese Woche "
                    + h.adoptedIn(wk) + "/" + cfg().perWeek + " · insgesamt " + h.total + " ").withStyle(ChatFormatting.GOLD);
            if (h.adoptedIn(wk) > 0) {
                head.append(WerkstattTexte.button("Woche zurücksetzen", "/markt tierheim admin zuruecksetzen " + h.name, "Wochenlimit freigeben", ChatFormatting.GREEN));
            }
            out.add(head);
            for (Tierheim.Tier t : h.tiere) {
                pets++;
                out.add(Component.literal("  " + t.id + " ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.literal(t.name + " – " + t.describe() + (t.entity.isEmpty() ? " (im Eimer)" : "") + " · " + TierheimService.fmt(t.price) + " ")
                                .withStyle(ChatFormatting.WHITE))
                        .append(WerkstattTexte.button("streichen", "/markt tierheim admin entfernen " + h.name + " " + t.id,
                                "Aus der Liste streichen (z. B. verloren gegangen)", ChatFormatting.RED)));
            }
        }
        out.addFirst(Component.literal("Brandts Tierheim: " + pets + " Haustiere" + (cfg().enabled ? "" : " (abgeschaltet)") + " · Woche ab " + wk));
        return out;
    }

    /** Wochenlimit eines Spielers zurücksetzen. @return Meldung */
    public static String adminReset(String name) {
        UUID id = resolve(name);
        Tierheim.Halter h = id == null ? null : TierheimService.find(id);
        if (h == null) return name + " hat noch nichts im Tierheim adoptiert.";
        boolean had = h.adoptedIn(TierheimService.week()) > 0;
        h.resetWeek();
        MarktRuntime.saveSoon();
        return had ? h.name + " darf diese Woche wieder adoptieren." : h.name + " hatte diese Woche noch nicht adoptiert.";
    }

    /** Haustier aus der Liste streichen (Tier selbst bleibt, wo es ist). @return Meldung */
    public static String adminRemove(String name, String pet) {
        UUID id = resolve(name);
        Tierheim.Halter h = id == null ? null : TierheimService.find(id);
        if (h == null) return name + " hat keine Haustiere aus dem Tierheim.";
        Tierheim.Tier t = h.find(pet);
        if (t == null) return h.name + " hat kein Haustier „" + pet + "“ (/markt tierheim admin liste " + h.name + ").";
        h.tiere.remove(t);
        MarktRuntime.saveSoon();
        return t.name + " (" + t.describe() + ", " + t.id + ") aus der Liste von " + h.name + " gestrichen – noch " + h.tiere.size() + " Haustiere.";
    }
}
