package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.WerkstattConfig;
import de.twogg.markt.core.Werkstatt;
import de.twogg.markt.data.Stacks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import static de.twogg.markt.server.WerkstattService.cfg;

/** Chat-Texte von Brandts Werkstatt: Knöpfe, Teilenamen mit Vorschau, Fertigmeldung und Übersicht. */
public final class WerkstattTexte {
    private WerkstattTexte() {}

    /** Klickbarer Text „[…]“, der einen Befehl ausführt. */
    static MutableComponent button(String label, String command, String hint, ChatFormatting color) {
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(color)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint))));
    }

    /** Name des Teils (übersetzt beim Spieler) mit Item-Vorschau beim Darüberfahren. */
    static MutableComponent itemName(ItemStack s, String fallback) {
        if (s == null || s.isEmpty()) return Component.literal(fallback).withStyle(ChatFormatting.WHITE);
        ItemStackTemplate t = ItemStackTemplate.fromNonEmptyStack(s);
        return s.getHoverName().copy().withStyle(st -> st.withColor(ChatFormatting.WHITE).withHoverEvent(new HoverEvent.ShowItem(t)));
    }

    static ItemStack stack(Werkstatt.Auftrag a) {
        var server = MarktRuntime.server();
        return server == null ? ItemStack.EMPTY : Stacks.fromJson(server.registryAccess(), a.item);
    }

    /** „im Materiallager“ bzw. „bei Brandt“. */
    static String place() {
        String pl = cfg().place;
        return pl == null || pl.isBlank() ? "bei " + cfg().npc : pl;
    }

    /** „Deine Spitzhacke ist fertig – hol sie im Materiallager ab.“ */
    static Component readyText(Werkstatt.Auftrag a) {
        Werkstatt.Noun n = Werkstatt.noun(a.itemId);
        ItemStack s = stack(a);
        MutableComponent out = Component.empty().withStyle(ChatFormatting.YELLOW);
        if (n.known()) {
            out.append(n.possessive() + " ").append(itemNameAs(s, n.word())).append(" " + n.verb());
        } else {
            out.append("Dein Auftrag ").append(itemName(s, a.itemId)).append(" " + n.verb());
        }
        String pron = n.known() ? n.pronoun() : "ihn";
        if (a.returned) out.append(" zurück (nicht repariert, Gebühr erstattet) – hol " + pron + " " + place() + " ab.");
        else out.append(" fertig – hol " + pron + " " + place() + " ab.");
        return out;
    }

    /** Kurzname („Spitzhacke“) mit Vorschau des echten Teils beim Darüberfahren. */
    static MutableComponent itemNameAs(ItemStack s, String word) {
        MutableComponent c = Component.literal(word).withStyle(ChatFormatting.WHITE);
        if (s != null && !s.isEmpty()) {
            ItemStackTemplate t = ItemStackTemplate.fromNonEmptyStack(s);
            c = c.withStyle(st -> st.withHoverEvent(new HoverEvent.ShowItem(t)));
        }
        return c;
    }

    /** Übersicht im Chat. {@code intro}: mit Begrüßung (vom NPC geöffnet). */
    public static void menu(ServerPlayer p, boolean intro) {
        if (!WerkstattService.enabled()) {
            p.sendSystemMessage(Component.literal("Die Werkstatt ist gerade geschlossen.").withStyle(ChatFormatting.GRAY));
            return;
        }
        WerkstattConfig c = cfg();
        long now = MarktRuntime.now();
        Werkstatt.Kunde k = WerkstattService.find(p.getUUID());
        p.sendSystemMessage(Component.literal("— " + c.npc + "s Werkstatt —").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (intro) {
            WerkstattService.NPC.say(p, "Gib mir dein beschädigtes Werkzeug, deine Waffe oder ein Rüstungsteil – in " + Werkstatt.remainingText(c.minutes * 60_000L)
                    + " ist es wie neu. Verzauberungen bleiben, wie sie sind.");
        }
        int marken = k == null ? 0 : k.marken;
        if (c.tokens && marken > 0) {
            p.sendSystemMessage(Component.literal(" Werkstattmarken: " + marken + " (je eine Reparatur gratis)").withStyle(ChatFormatting.AQUA));
        }
        int n = k == null ? 0 : k.auftraege.size();
        if (n == 0) {
            p.sendSystemMessage(Component.literal(" Keine Aufträge.").withStyle(ChatFormatting.GRAY));
        } else {
            p.sendSystemMessage(Component.literal(" Aufträge (" + n + "/" + c.maxOrders + "):").withStyle(ChatFormatting.GRAY));
            for (Werkstatt.Auftrag a : k.auftraege) p.sendSystemMessage(line(a, now));
        }
        MutableComponent row = Component.literal(" ");
        row.append(button("Abgeben", "/werkstatt abgeben", "Teil in der Haupthand abgeben – Brandt nennt dir erst den Preis", ChatFormatting.GREEN));
        if (k != null && !Werkstatt.ready(k, now).isEmpty()) {
            row.append(" ").append(button("Abholen", "/werkstatt abholen", "Fertige Teile mitnehmen", ChatFormatting.AQUA));
        }
        row.append(" ").append(button("Aktualisieren", "/werkstatt liste", "Liste neu anzeigen", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
        if (c.onlyAtNpc && !WerkstattService.nearNpc(p)) {
            p.sendSystemMessage(Component.literal(" Abgeben und Abholen nur bei " + c.npc + " (" + place() + ").").withStyle(ChatFormatting.GRAY));
        }
    }

    static Component line(Werkstatt.Auftrag a, long now) {
        MutableComponent out = Component.literal("  • ").withStyle(ChatFormatting.GRAY);
        out.append(itemName(stack(a), a.itemId));
        String state = a.returned ? "zurückgegeben, abholbereit" : a.ready(now) ? "fertig ✔" : "fertig in " + Werkstatt.remainingText(a.remaining(now));
        out.append(Component.literal(" – " + state).withStyle(a.ready(now) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        out.append(Component.literal(a.marke ? " · Werkstattmarke" : a.fee > 0 ? " · " + WerkstattService.fmt(a.fee) : "").withStyle(ChatFormatting.DARK_GRAY));
        return out;
    }
}
