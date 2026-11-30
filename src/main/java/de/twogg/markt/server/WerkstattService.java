package de.twogg.markt.server;

import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.Werkstatt;
import de.twogg.markt.data.Stacks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Brandts Werkstatt (seit 0.6.1.s1). Seit 0.7.0 im Reiter „Werkstatt“ von Brandts Fenster ({@link BrandtService},
 * {@link #info}, Abgeben aus beliebigem Inventarplatz); Clients vor 0.7.0 bekommen weiter das Chat-Menü mit klickbaren
 * Texten. Der Storyteller-NPC öffnet sie mit {@code markt werkstatt oeffnen {player}} (oder Brandts Laden); danach gelten
 * {@code /werkstatt abgeben} und {@code /werkstatt abholen}, solange der Spieler höchstens 8 Blöcke von der Stelle
 * entfernt bleibt ({@code werkstatt.onlyAtNpc}). Aufträge und Marken liegen in den Weltdaten; nach Abgeben und Abholen
 * werden Weltdaten und Spielerdaten sofort geschrieben.
 */
public final class WerkstattService {
    private WerkstattService() {}

    private static final double RANGE_SQ = 8 * 8;
    /** Wo der Spieler Brandt zuletzt angesprochen hat (Werkstatt oder Laden). */
    private static final Map<UUID, GlobalPos> AT = new HashMap<>();
    /** Gerade eingeloggt: beim nächsten Takt Marken und fertige Aufträge melden. */
    private static final Set<UUID> JOINED = new HashSet<>();

    public enum Mode { KONTO, BAR, MARKE }

    static MarktConfig.Werkstatt cfg() {
        return MarktRuntime.config().werkstatt;
    }

    public static boolean enabled() {
        return MarktRuntime.running() && cfg().enabled;
    }

    static Werkstatt.Kunde kunde(UUID id, String name) {
        Werkstatt.Kunde k = MarktRuntime.data().werkstatt.computeIfAbsent(id.toString(), x -> new Werkstatt.Kunde());
        if (name != null && !name.isBlank()) k.name = name;
        return k;
    }

    static Werkstatt.Kunde kunde(ServerPlayer p) {
        return kunde(p.getUUID(), p.getGameProfile().name());
    }

    static Werkstatt.Kunde find(UUID id) {
        return MarktRuntime.data().werkstatt.get(id.toString());
    }

    // ------------------------------------------------------------------ bei Brandt

    /** Spieler spricht gerade mit Brandt (Werkstatt oder Laden geöffnet). */
    public static void atNpc(ServerPlayer p) {
        AT.put(p.getUUID(), new GlobalPos(p.level().dimension(), p.blockPosition().immutable()));
    }

    /** Steht der Spieler noch bei Brandt? Ohne {@code onlyAtNpc} immer. */
    public static boolean nearNpc(ServerPlayer p) {
        if (!cfg().onlyAtNpc) return true;
        GlobalPos at = AT.get(p.getUUID());
        if (at == null || !p.level().dimension().equals(at.dimension())) return false;
        BlockPos pos = at.pos();
        return p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= RANGE_SQ;
    }

    /** Wo der Spieler Brandt zuletzt angesprochen hat, oder {@code null} (auch fürs Tierheim, seit 0.6.1.s2). */
    static GlobalPos npcAt(UUID id) {
        return AT.get(id);
    }

    public static void forget(UUID id) {
        AT.remove(id);
        JOINED.remove(id);
    }

    public static void join(ServerPlayer p) {
        JOINED.add(p.getUUID());
    }

    // ------------------------------------------------------------------ Texte

    private static MutableComponent npc() {
        return Component.literal(cfg().npc + ": ").withStyle(ChatFormatting.GOLD);
    }

    private static void say(ServerPlayer p, Component text) {
        p.sendSystemMessage(npc().append(text));
    }

    private static void say(ServerPlayer p, String text) {
        say(p, Component.literal(text).withStyle(ChatFormatting.YELLOW));
    }

    private static void fail(ServerPlayer p, String text) {
        p.sendSystemMessage(npc().append(Component.literal(text).withStyle(ChatFormatting.RED)));
    }

    /** Antworten in den Chat (Chat-Menü, {@code /werkstatt}). */
    static Reply chat(ServerPlayer p) {
        return new Reply() {
            @Override
            public void ok(Component text) {
                say(p, text);
            }

            @Override
            public void fail(String text) {
                WerkstattService.fail(p, text);
            }
        };
    }

    /** Antworten in Brandts Fenster (Fußzeile); Erfolge zusätzlich im Chat. */
    static Reply.Window window(ServerPlayer p) {
        return new Reply.Window(text -> say(p, text));
    }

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

    private static ItemStack stack(Werkstatt.Auftrag a) {
        var server = MarktRuntime.server();
        return server == null ? ItemStack.EMPTY : Stacks.fromJson(server.registryAccess(), a.item);
    }

    /** „im Materiallager“ bzw. „bei Brandt“. */
    private static String place() {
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
    private static MutableComponent itemNameAs(ItemStack s, String word) {
        MutableComponent c = Component.literal(word).withStyle(ChatFormatting.WHITE);
        if (s != null && !s.isEmpty()) {
            ItemStackTemplate t = ItemStackTemplate.fromNonEmptyStack(s);
            c = c.withStyle(st -> st.withHoverEvent(new HoverEvent.ShowItem(t)));
        }
        return c;
    }

    private static String fmt(long tenths) {
        return MarktRuntime.fmt(tenths);
    }

    // ------------------------------------------------------------------ Übersicht

    /** {@code markt werkstatt oeffnen <spieler>}: Brandt begrüßt, zeigt Aufträge und Knöpfe. */
    public static String open(ServerPlayer p) {
        if (!enabled()) return "Brandts Werkstatt ist abgeschaltet (werkstatt.enabled).";
        atNpc(p);
        Pay.settle(p);
        menu(p, true);
        return null;
    }

    /** Übersicht im Chat. {@code intro}: mit Begrüßung (vom NPC geöffnet). */
    public static void menu(ServerPlayer p, boolean intro) {
        if (!enabled()) {
            p.sendSystemMessage(Component.literal("Die Werkstatt ist gerade geschlossen.").withStyle(ChatFormatting.GRAY));
            return;
        }
        MarktConfig.Werkstatt c = cfg();
        long now = MarktRuntime.now();
        Werkstatt.Kunde k = find(p.getUUID());
        p.sendSystemMessage(Component.literal("— " + c.npc + "s Werkstatt —").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (intro) {
            say(p, "Gib mir dein beschädigtes Werkzeug, deine Waffe oder ein Rüstungsteil – in " + Werkstatt.remainingText(c.minutes * 60_000L)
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
        if (c.onlyAtNpc && !nearNpc(p)) {
            p.sendSystemMessage(Component.literal(" Abgeben und Abholen nur bei " + c.npc + " (" + place() + ").").withStyle(ChatFormatting.GRAY));
        }
    }

    private static Component line(Werkstatt.Auftrag a, long now) {
        MutableComponent out = Component.literal("  • ").withStyle(ChatFormatting.GRAY);
        out.append(itemName(stack(a), a.itemId));
        String state = a.returned ? "zurückgegeben, abholbereit" : a.ready(now) ? "fertig ✔" : "fertig in " + Werkstatt.remainingText(a.remaining(now));
        out.append(Component.literal(" – " + state).withStyle(a.ready(now) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        out.append(Component.literal(a.marke ? " · Werkstattmarke" : a.fee > 0 ? " · " + fmt(a.fee) : "").withStyle(ChatFormatting.DARK_GRAY));
        return out;
    }

    // ------------------------------------------------------------------ Abgeben

    /** Kennung des Teils in der Hand (Klick auf einen alten Knopf soll nicht ein anderes Teil abgeben). */
    static String code(ServerPlayer p, ItemStack s) {
        return Integer.toHexString(Stacks.toString(p.level().registryAccess(), s).hashCode() & 0x7fffffff);
    }

    /** Fehler, warum das Teil nicht angenommen wird, sonst {@code null}. */
    static String check(ItemStack s) {
        if (s.isEmpty()) return "Nimm das Teil, das ich reparieren soll, in die Haupthand.";
        if (!s.isDamageableItem()) return "Das hat keine Haltbarkeit – da gibt es nichts zu reparieren.";
        if (s.getCount() != 1) return "Bitte einzeln abgeben.";
        if (!s.isDamaged()) return "Das ist doch noch heil – unbeschädigte Teile nehme ich nicht an.";
        return null;
    }

    static long fee(ItemStack s) {
        return Werkstatt.fee(cfg(), Stacks.id(s), s.getDamageValue(), s.getMaxDamage(), enchanted(s));
    }

    /** Verzaubert im Sinne der Werkstatt: mindestens eine Verzauberung, die kein Fluch ist (seit 0.7.0). */
    static boolean enchanted(ItemStack s) {
        var e = s.getEnchantments();
        int curses = 0;
        for (var h : e.keySet()) if (h.is(net.minecraft.tags.EnchantmentTags.CURSE)) curses++;
        return Werkstatt.enchanted(e.size(), curses);
    }

    /** {@code /werkstatt abgeben}: Preis nennen und fragen. */
    public static void quote(ServerPlayer p) {
        if (!enabled()) {
            fail(p, "Die Werkstatt ist gerade geschlossen.");
            return;
        }
        MarktConfig.Werkstatt c = cfg();
        ItemStack s = p.getMainHandItem();
        String err = check(s);
        if (err != null) {
            fail(p, err);
            return;
        }
        Werkstatt.Kunde k = find(p.getUUID());
        if (!Werkstatt.hasRoom(k, c.maxOrders)) {
            fail(p, "Ich habe schon " + c.maxOrders + " Teile von dir in Arbeit – hol erst etwas ab.");
            return;
        }
        long fee = fee(s);
        String code = code(p, s);
        MutableComponent t = Component.empty().withStyle(ChatFormatting.YELLOW);
        t.append(itemName(s, Stacks.id(s))).append(", zu " + Werkstatt.wearPercent(s.getDamageValue(), s.getMaxDamage()) + " % abgenutzt"
                + (enchanted(s) ? ", verzaubert" : "") + ". Reparatur " + fmt(fee) + ", fertig in " + Werkstatt.remainingText(c.minutes * 60_000L) + ".");
        say(p, t);
        if (c.onlyAtNpc && !nearNpc(p)) {
            fail(p, "Bring es zu mir " + place() + " – dort kannst du es abgeben.");
            return;
        }
        int marken = k == null ? 0 : k.marken;
        MutableComponent row = Component.literal(" ");
        if (c.tokens && marken > 0) {
            if (c.tokenAuto) {
                row.append(button("Abgeben – mit Werkstattmarke (gratis)", "/werkstatt abgeben marke " + code,
                        "Eine von " + marken + " Marken einlösen", ChatFormatting.AQUA));
                row.append(" ").append(button("Lieber zahlen", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
            } else {
                p.sendSystemMessage(Component.literal(" Werkstattmarke einlösen? Du hast " + marken + ".").withStyle(ChatFormatting.AQUA));
                row.append(button("Ja", "/werkstatt abgeben marke " + code, "Marke einlösen – die Reparatur ist gratis", ChatFormatting.AQUA));
                row.append(" ").append(button("Nein, zahlen (" + fmt(fee) + ")", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
            }
        } else {
            row.append(button("Abgeben – " + fmt(fee) + " zahlen", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
        }
        if (MarktRuntime.config().stalls.allowCash) {
            row.append(" ").append(button("bar", "/werkstatt abgeben bar " + code, fmt(fee) + " in bar", ChatFormatting.DARK_GREEN));
        }
        row.append(" ").append(button("Abbrechen", "/werkstatt liste", "Nichts abgeben", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
    }

    /**
     * Teil aus der Haupthand abgeben. {@code code}: Kennung aus dem Angebot ({@code null} = ohne Prüfung, z. B. getippt).
     *
     * @return {@code true}, wenn der Auftrag angelegt ist
     */
    public static boolean submit(ServerPlayer p, Mode mode, String code) {
        return submit(p, p.getInventory().getSelectedSlot(), mode, code, chat(p), true);
    }

    /**
     * Teil aus einem Inventarplatz abgeben (seit 0.7.0, Fenster: {@code hand = false}). {@code code}: Kennung des Stapels
     * aus der Ansicht – liegt inzwischen etwas anderes im Platz, wird nichts abgebucht.
     */
    static boolean submit(ServerPlayer p, int slot, Mode mode, String code, Reply out, boolean hand) {
        if (!enabled()) {
            out.fail("Die Werkstatt ist gerade geschlossen.");
            return false;
        }
        MarktConfig.Werkstatt c = cfg();
        if (c.onlyAtNpc && !nearNpc(p)) {
            out.fail("Abgeben geht nur bei mir " + place() + ".");
            return false;
        }
        var inv = p.getInventory();
        ItemStack s = slot >= 0 && slot < inv.getContainerSize() ? inv.getItem(slot) : ItemStack.EMPTY;
        if (!hand && s.isEmpty()) {
            out.fail("Das Teil liegt nicht mehr in deinem Inventar.");
            return false;
        }
        String err = check(s);
        if (err != null) {
            out.fail(err);
            return false;
        }
        if (code != null && !code.isBlank() && !code.equals(code(p, s))) {
            if (hand) {
                out.fail("Du hältst inzwischen etwas anderes in der Hand – schau dir erst den neuen Preis an.");
                quote(p);
            } else {
                out.fail("Das Teil hat sich inzwischen verändert – schau dir den neuen Preis an.");
            }
            return false;
        }
        Werkstatt.Kunde k = kunde(p);
        if (!Werkstatt.hasRoom(k, c.maxOrders)) {
            out.fail("Ich habe schon " + c.maxOrders + " Teile von dir in Arbeit – hol erst etwas ab.");
            return false;
        }
        long fee = fee(s);
        // erst prüfen, ob sich das Teil speichern lässt – sonst nichts abbuchen und nichts nehmen
        com.google.gson.JsonElement json = Stacks.toJson(p.level().registryAccess(), s.copy());
        if (json == null || json.isJsonNull()) {
            out.fail("Dieses Teil kann ich nicht annehmen.");
            return false;
        }
        String what = Werkstatt.noun(Stacks.id(s)).known() ? Werkstatt.noun(Stacks.id(s)).word() : Stacks.id(s);
        boolean marke = mode == Mode.MARKE;
        if (marke) {
            if (!c.tokens) {
                out.fail("Werkstattmarken nehme ich gerade nicht an.");
                return false;
            }
            if (!k.useMarke()) {
                out.fail("Du hast keine Werkstattmarke.");
                return false;
            }
        } else {
            TxResult tx = Pay.charge(p, fee, mode == Mode.BAR, "markt:werkstatt", "Werkstatt: " + what + " reparieren");
            if (!tx.ok()) {
                out.fail(tx.message());
                return false;
            }
        }
        ItemStack taken = inv.getItem(slot).copy();
        inv.setItem(slot, ItemStack.EMPTY);
        inv.setChanged();
        p.containerMenu.broadcastChanges();
        long now = MarktRuntime.now();
        Werkstatt.Auftrag a = new Werkstatt.Auftrag();
        a.id = "r" + (MarktRuntime.data().nextRepair++);
        a.item = json;
        a.itemId = Stacks.id(taken);
        a.material = Werkstatt.material(a.itemId, c.items);
        a.damage = taken.getDamageValue();
        a.maxDamage = taken.getMaxDamage();
        a.fee = marke ? 0 : fee;
        a.cash = mode == Mode.BAR && MarktRuntime.config().stalls.allowCash;
        a.marke = marke;
        a.created = now;
        a.readyAt = now + c.minutes * 60_000L;
        k.auftraege.add(a);
        persist(p);
        TwoggMarkt.LOGGER.info("Werkstatt: {} gibt {} ab ({} % abgenutzt, {}), Auftrag {}", p.getGameProfile().name(), a.itemId, a.wearPercent(),
                marke ? "Werkstattmarke" : fmt(fee), a.id);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.4f, 1.3f);
        MutableComponent t = Component.literal("Abgemacht. ").withStyle(ChatFormatting.YELLOW);
        t.append(itemName(taken, a.itemId)).append((marke ? " gegen eine Werkstattmarke" + (k.marken > 0 ? " (noch " + k.marken + ")" : "")
                : " für " + fmt(fee)) + " – in " + Werkstatt.remainingText(a.remaining(now)) + " ist es fertig. Ich sag dir Bescheid.");
        out.ok(t);
        return true;
    }

    /** Weltdaten und Spielerdaten sofort schreiben (Teil darf bei einem Absturz nie verschwinden). */
    static void persist(ServerPlayer p) {
        MarktRuntime.save();
        try {
            var server = MarktRuntime.server();
            if (server != null && p != null) ((de.twogg.markt.mixin.PlayerListAccessor) server.getPlayerList()).markt$save(p);
        } catch (RuntimeException e) {
            TwoggMarkt.LOGGER.warn("Markt: Spielerdaten von {} nicht sofort gespeichert: {}", p.getGameProfile().name(), e.toString());
        }
    }

    // ------------------------------------------------------------------ Abholen

    /** {@code /werkstatt abholen}: fertige Teile ins Inventar; ist es voll, bleibt der Rest in der Werkstatt. */
    public static void pickup(ServerPlayer p) {
        pickup(p, chat(p));
    }

    static void pickup(ServerPlayer p, Reply out) {
        if (!enabled()) {
            out.fail("Die Werkstatt ist gerade geschlossen.");
            return;
        }
        if (cfg().onlyAtNpc && !nearNpc(p)) {
            out.fail("Abholen geht nur bei mir " + place() + ".");
            return;
        }
        long now = MarktRuntime.now();
        Werkstatt.Kunde k = find(p.getUUID());
        List<Werkstatt.Auftrag> ready = Werkstatt.ready(k, now);
        if (ready.isEmpty()) {
            if (k == null || k.auftraege.isEmpty()) out.fail("Ich habe nichts von dir in der Werkstatt.");
            else {
                Werkstatt.Auftrag next = k.auftraege.stream().min(java.util.Comparator.comparingLong(a -> a.readyAt)).orElseThrow();
                out.fail("Noch nichts fertig – das Nächste in " + Werkstatt.remainingText(next.remaining(now)) + ".");
            }
            return;
        }
        int given = 0;
        boolean full = false;
        List<Werkstatt.Auftrag> done = new ArrayList<>();
        for (Werkstatt.Auftrag a : ready) {
            ItemStack s = stack(a);
            if (s.isEmpty()) {
                out.fail("Ein Teil (" + a.itemId + ", Auftrag " + a.id + ") kann ich gerade nicht herausgeben – das Item gibt es auf dem Server nicht. "
                        + "Es bleibt sicher hier; sag der Serverleitung Bescheid.");
                continue;
            }
            if (p.getInventory().getFreeSlot() < 0) {
                full = true;
                break;
            }
            if (!a.returned) s.setDamageValue(0);   // nur die Haltbarkeit – alle anderen Daten bleiben, auch die Amboss-Kosten
            ItemStack give = s.copy();
            if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
            done.add(a);
            given++;
            MutableComponent t = Component.literal("Bitte schön: ").withStyle(ChatFormatting.YELLOW);
            t.append(itemName(s, a.itemId)).append(a.returned ? " (unverändert zurück)." : " – wie neu.");
            out.ok(t);
        }
        if (given > 0) {
            k.auftraege.removeAll(done);
            p.getInventory().setChanged();
            p.containerMenu.broadcastChanges();
            persist(p);
            TwoggMarkt.LOGGER.info("Werkstatt: {} holt {} Teil(e) ab", p.getGameProfile().name(), given);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.4f, 1.4f);
        }
        if (full) {
            out.fail("Dein Inventar ist voll – mach Platz, der Rest bleibt solange sicher bei mir.");
        }
    }

    // ------------------------------------------------------------------ Fenster (seit 0.7.0)

    /** Reiter „Werkstatt“ in Brandts Fenster: beschädigte Teile im Inventar mit Preis, Aufträge, Marken. */
    static de.twogg.markt.net.Views.WerkstattInfo info(ServerPlayer p) {
        MarktConfig.Werkstatt c = cfg();
        var out = new de.twogg.markt.net.Views.WerkstattInfo();
        out.maxOrders = c.maxOrders;
        out.minutes = c.minutes;
        out.tokensOn = c.tokens;
        var reg = p.level().registryAccess();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || check(s) != null) continue;
            var l = new de.twogg.markt.net.Views.RepairLine();
            l.slot = i;
            l.code = code(p, s);
            l.item = Stacks.toString(reg, s);
            l.wear = Werkstatt.wearPercent(s.getDamageValue(), s.getMaxDamage());
            l.enchanted = enchanted(s);
            l.fee = fee(s);
            out.items.add(l);
        }
        Werkstatt.Kunde k = find(p.getUUID());
        long now = MarktRuntime.now();
        if (k != null) {
            out.tokens = k.marken;
            for (Werkstatt.Auftrag a : k.auftraege) {
                var o = new de.twogg.markt.net.Views.OrderLine();
                o.id = a.id;
                o.item = a.item == null ? "" : a.item.toString();
                o.itemId = a.itemId;
                o.remaining = a.remaining(now);
                o.returned = a.returned;
                o.marke = a.marke;
                o.fee = a.fee;
                out.orders.add(o);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Takt, Login

    /** Alle 5 s: Fertigmeldungen an Spieler, die online sind; nach dem Login Marken und Erinnerungen. */
    public static void tick() {
        if (!enabled()) return;
        var server = MarktRuntime.server();
        long now = MarktRuntime.now();
        for (Map.Entry<String, Werkstatt.Kunde> e : MarktRuntime.data().werkstatt.entrySet()) {
            Werkstatt.Kunde k = e.getValue();
            UUID id;
            try {
                id = UUID.fromString(e.getKey());
            } catch (IllegalArgumentException ex) {
                continue;
            }
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            boolean joined = JOINED.remove(id);
            if (k.markenNeu > 0) {
                say(p, Component.literal("Für deine " + (k.markenNeu == 1 ? "Schicht habe ich dir eine Werkstattmarke" : "Schichten habe ich dir "
                        + k.markenNeu + " Werkstattmarken") + " gutgeschrieben (jetzt " + k.marken + ").").withStyle(ChatFormatting.AQUA));
                k.markenNeu = 0;
                MarktRuntime.markDirty();
            }
            for (Werkstatt.Auftrag a : joined ? Werkstatt.ready(k, now) : Werkstatt.due(k, now)) {
                p.sendSystemMessage(npc().append(readyText(a)).append(" ")
                        .append(button("Abholen", "/werkstatt abholen", "Bei " + cfg().npc + " abholen", ChatFormatting.AQUA)));
                if (!a.notified) {
                    a.notified = true;
                    MarktRuntime.markDirty();
                }
            }
        }
        JOINED.clear();   // wer kein Werkstatt-Konto hat, hat auch nichts zu melden
    }

    /** Beim Öffnen von Brandts Laden: kurzer Hinweis auf fertige Teile. */
    public static void hint(ServerPlayer p) {
        if (!enabled()) return;
        Werkstatt.Kunde k = find(p.getUUID());
        List<Werkstatt.Auftrag> ready = Werkstatt.ready(k, MarktRuntime.now());
        if (ready.isEmpty()) return;
        p.sendSystemMessage(npc().append(Component.literal(ready.size() == 1 ? "Ein Teil aus der Werkstatt ist fertig. "
                : ready.size() + " Teile aus der Werkstatt sind fertig. ").withStyle(ChatFormatting.YELLOW))
                .append(button("Abholen", "/werkstatt abholen", "Fertige Teile mitnehmen", ChatFormatting.AQUA)));
    }

    // ------------------------------------------------------------------ Marken (für TwoGG Icebreaker)

    /**
     * Werkstattmarke gutschreiben (Schicht geleistet). {@code key} verhindert doppelte Vergabe (z. B.
     * {@code icebreaker:2026-11-29}). {@code announced}: der Aufrufer hat dem Spieler schon Bescheid gesagt; sonst meldet
     * Brandt die Marke selbst (im nächsten Takt bzw. beim nächsten Login). {@code null} = Bescheid nur, wenn der Spieler
     * gerade offline ist. @return Marken danach (&gt; 0), 0 = Schlüssel schon vergeben, −1 = Werkstatt aus
     */
    public static int grantToken(UUID id, String name, String key, Boolean announced) {
        if (!enabled() || !cfg().tokens || id == null) return -1;
        Werkstatt.Kunde k = kunde(id, name);
        if (!k.grant(key)) return 0;
        var server = MarktRuntime.server();
        boolean online = server != null && server.getPlayerList().getPlayer(id) != null;
        if (announced == null ? !online : !announced) k.markenNeu++;
        MarktRuntime.saveSoon();
        TwoggMarkt.LOGGER.info("Werkstatt: Werkstattmarke für {} ({}), jetzt {}", k.name, key, k.marken);
        return k.marken;
    }

    public static int tokens(UUID id) {
        if (!enabled() || id == null) return -1;
        Werkstatt.Kunde k = find(id);
        return k == null ? 0 : k.marken;
    }

    // ------------------------------------------------------------------ Verwaltung

    /** UUID zu einem Namen: online zuerst, sonst aus den Werkstatt-Konten. */
    static UUID resolve(String name) {
        var server = MarktRuntime.server();
        ServerPlayer online = server == null ? null : server.getPlayerList().getPlayer(name);
        if (online != null) return online.getUUID();
        for (Map.Entry<String, Werkstatt.Kunde> e : MarktRuntime.data().werkstatt.entrySet()) {
            if (e.getValue().name.equalsIgnoreCase(name)) {
                try {
                    return UUID.fromString(e.getKey());
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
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
                head.append(button("fertig", "/markt werkstatt admin fertig " + k.name, "Alle Aufträge sofort fertig", ChatFormatting.GREEN)).append(" ")
                        .append(button("zurückgeben", "/markt werkstatt admin zurueckgeben " + k.name,
                                "Unrepariert zurück, Gebühr/Marke erstatten", ChatFormatting.RED));
            }
            out.add(head);
            for (Werkstatt.Auftrag a : k.auftraege) {
                orders++;
                out.add(Component.literal("  " + a.id + " ").withStyle(ChatFormatting.DARK_GRAY).append(line(a, now)));
            }
        }
        out.addFirst(Component.literal("Brandts Werkstatt: " + orders + " offene Aufträge" + (cfg().enabled ? "" : " (abgeschaltet)")));
        return out;
    }

    /** Alle Aufträge eines Spielers sofort fertig. @return Meldung */
    public static String adminFinish(String name) {
        UUID id = resolve(name);
        Werkstatt.Kunde k = id == null ? null : find(id);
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
        Werkstatt.Kunde k = id == null ? null : find(id);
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
                ItemStack s = stack(a);
                if (s.isEmpty() || p.getInventory().getFreeSlot() < 0) continue;
                ItemStack give = s.copy();
                if (!p.getInventory().add(give) && !give.isEmpty()) p.drop(give, false);
                done.add(a);
            }
            direct = done.size();
            if (direct > 0) {
                k.auftraege.removeAll(done);
                persist(p);
            }
            say(p, Component.literal("Die Marktleitung hat deine Werkstatt-Aufträge zurückgezogen" + (direct > 0 ? " – " + direct + " Teil(e) liegen wieder in deinem Inventar" : "")
                    + (k.auftraege.isEmpty() ? "." : ", der Rest liegt " + place() + " zum Abholen bereit.")
                    + (refund > 0 ? " Gebühr " + fmt(refund) + " erstattet." : "") + (tokens > 0 ? " " + tokens + " Werkstattmarke(n) zurück." : ""))
                    .withStyle(ChatFormatting.YELLOW));
        }
        return n + " Auftrag/Aufträge von " + k.name + " zurückgegeben (" + direct + " direkt ins Inventar), erstattet " + fmt(refund)
                + (tokens > 0 ? " und " + tokens + " Marke(n)" : "") + ".";
    }

    /** Marken eines Spielers setzen. @return Meldung */
    public static String adminTokens(String name, int count) {
        UUID id = resolve(name);
        if (id == null) return "Unbekannter Spieler: " + name + " (muss online sein oder schon in der Werkstatt gewesen).";
        Werkstatt.Kunde k = kunde(id, null);
        if (k.name.isBlank()) k.name = name;
        k.marken = Math.max(0, count);
        MarktRuntime.saveSoon();
        return k.name + " hat jetzt " + k.marken + " Werkstattmarke(n).";
    }
}
