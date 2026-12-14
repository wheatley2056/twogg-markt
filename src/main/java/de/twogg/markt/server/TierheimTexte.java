package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.TierheimConfig;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import static de.twogg.markt.server.TierheimService.cfg;

/** Chat-Texte des Tierheims: Übersicht mit Knöpfen, Beschreibungen, Namensfeld. */
public final class TierheimTexte {
    private TierheimTexte() {}

    /** „[Namen eingeben]“: füllt die Chatzeile vor, der Spieler tippt nur noch den Namen. */
    static MutableComponent suggest(String label, String command, String hint) {
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.SuggestCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint))));
    }

    /** „Eine Katze, schwarz“. */
    static String what(Art a, Variante v) {
        return a.genus.article + " " + TierheimService.label(a) + (v == null ? "" : ", " + v.label());
    }

    /** Übersicht im Chat. {@code intro}: mit Begrüßung (vom TierheimService.NPC geöffnet). */
    public static void menu(ServerPlayer p, boolean intro) {
        if (!TierheimService.enabled()) {
            p.sendSystemMessage(Component.literal("Das Tierheim ist gerade geschlossen.").withStyle(ChatFormatting.GRAY));
            return;
        }
        TierheimConfig c = cfg();
        Tierheim.Halter h = TierheimService.find(p.getUUID());
        p.sendSystemMessage(Component.literal("— " + c.npc + "s Tierheim —").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (intro) {
            TierheimService.NPC.say(p, "Hier warten ein paar Tiere auf ein Zuhause. Such dir eins aus – " + (c.perWeek == 1 ? "eins pro Woche" : c.perWeek + " pro Woche")
                    + ", und du gibst ihm einen Namen.");
        }
        int n = h == null ? 0 : h.tiere.size();
        MutableComponent pets = Component.literal(" Deine Haustiere: " + n + "/" + c.maxPets).withStyle(ChatFormatting.GRAY);
        if (n > 0) {
            List<String> names = new ArrayList<>();
            for (Tierheim.Tier t : h.tiere) names.add(t.name + " (" + t.describe() + ")");
            pets.append(Component.literal(" · " + String.join(", ", names)).withStyle(ChatFormatting.WHITE));
        }
        p.sendSystemMessage(pets);
        int left = Tierheim.left(h, TierheimService.week(), c.perWeek);
        if (Tierheim.blocker(h, TierheimService.week(), c.perWeek, c.maxPets) != Tierheim.Block.FULL) p.sendSystemMessage(Component.literal(left > 0 ? " Diese Woche: noch " + left + (left == 1 ? " Adoption" : " Adoptionen") + " frei."
                : " Diese Woche schon adoptiert – nächste Adoption ab " + TierheimService.nextWeekText() + ".").withStyle(left > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        String block = TierheimService.blocker(p);
        MutableComponent row = Component.literal(" ");
        boolean any = false;
        for (Art a : Art.values()) {
            if (!c.art(a).enabled) continue;
            if (any) row.append(" ");
            any = true;
            String hint = TierheimService.label(a) + " – " + MarktRuntime.fmt(TierheimService.price(a)) + "\n" + hoverText(a);
            ChatFormatting color = block == null ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY;
            row.append(WerkstattTexte.button(TierheimService.label(a) + " – " + MarktRuntime.fmt(TierheimService.price(a)), "/tierheim art " + a.key, hint, color));
        }
        if (!any) row.append(Component.literal("Gerade kein Tier da.").withStyle(ChatFormatting.GRAY));
        p.sendSystemMessage(row);
        if (block != null) p.sendSystemMessage(Component.literal(" " + block).withStyle(ChatFormatting.GRAY));
        else if (c.onlyAtNpc && !TierheimService.nearNpc(p)) {
            p.sendSystemMessage(Component.literal(" Adoptieren nur bei " + c.npc + " – sprich ihn an.").withStyle(ChatFormatting.GRAY));
        }
    }

    static String hoverText(Art a) {
        if (a.tamable) return "Gezähmt – folgt dir, setzt sich auf Befehl (Rechtsklick).";
        if (a.leashed()) return "Kommt an der Leine (die schenkt Brandt dir dazu).";
        return "Kommt im Eimer – kipp ihn ins Wasser, an Land trocknet er aus.";
    }
}
