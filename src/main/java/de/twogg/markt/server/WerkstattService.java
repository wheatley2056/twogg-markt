package de.twogg.markt.server;

import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.WerkstattConfig;
import de.twogg.markt.core.Uuids;
import de.twogg.markt.core.Werkstatt;
import de.twogg.markt.data.Stacks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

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

    static WerkstattConfig cfg() {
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

    static final Reply.Npc NPC = new Reply.Npc(() -> cfg().npc);

    private static Reply chat(ServerPlayer p) {
        return NPC.chat(p);
    }

    /** Antworten in Brandts Fenster (Fußzeile); Erfolge zusätzlich im Chat. */
    static Reply.Window window(ServerPlayer p) {
        return NPC.window(p);
    }

    static String fmt(long tenths) {
        return MarktRuntime.fmt(tenths);
    }

    // ------------------------------------------------------------------ Übersicht

    /** {@code markt werkstatt oeffnen <spieler>}: Brandt begrüßt, zeigt Aufträge und Knöpfe. */
    public static String open(ServerPlayer p) {
        if (!enabled()) return "Brandts Werkstatt ist abgeschaltet (werkstatt.enabled).";
        atNpc(p);
        Pay.settle(p);
        WerkstattTexte.menu(p, true);
        return null;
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
        return cfg().fee(Stacks.id(s), s.getDamageValue(), s.getMaxDamage(), enchanted(s));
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
            NPC.fail(p, "Die Werkstatt ist gerade geschlossen.");
            return;
        }
        WerkstattConfig c = cfg();
        ItemStack s = p.getMainHandItem();
        String err = check(s);
        if (err != null) {
            NPC.fail(p, err);
            return;
        }
        Werkstatt.Kunde k = find(p.getUUID());
        if (!Werkstatt.hasRoom(k, c.maxOrders)) {
            NPC.fail(p, "Ich habe schon " + c.maxOrders + " Teile von dir in Arbeit – hol erst etwas ab.");
            return;
        }
        long fee = fee(s);
        String code = code(p, s);
        MutableComponent t = Component.empty().withStyle(ChatFormatting.YELLOW);
        t.append(WerkstattTexte.itemName(s, Stacks.id(s))).append(", zu " + Werkstatt.wearPercent(s.getDamageValue(), s.getMaxDamage()) + " % abgenutzt"
                + (enchanted(s) ? ", verzaubert" : "") + ". Reparatur " + fmt(fee) + ", fertig in " + Werkstatt.remainingText(c.minutes * 60_000L) + ".");
        NPC.say(p, t);
        if (c.onlyAtNpc && !nearNpc(p)) {
            NPC.fail(p, "Bring es zu mir " + WerkstattTexte.place() + " – dort kannst du es abgeben.");
            return;
        }
        int marken = k == null ? 0 : k.marken;
        MutableComponent row = Component.literal(" ");
        if (c.tokens && marken > 0) {
            if (c.tokenAuto) {
                row.append(WerkstattTexte.button("Abgeben – mit Werkstattmarke (gratis)", "/werkstatt abgeben marke " + code,
                        "Eine von " + marken + " Marken einlösen", ChatFormatting.AQUA));
                row.append(" ").append(WerkstattTexte.button("Lieber zahlen", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
            } else {
                p.sendSystemMessage(Component.literal(" Werkstattmarke einlösen? Du hast " + marken + ".").withStyle(ChatFormatting.AQUA));
                row.append(WerkstattTexte.button("Ja", "/werkstatt abgeben marke " + code, "Marke einlösen – die Reparatur ist gratis", ChatFormatting.AQUA));
                row.append(" ").append(WerkstattTexte.button("Nein, zahlen (" + fmt(fee) + ")", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
            }
        } else {
            row.append(WerkstattTexte.button("Abgeben – " + fmt(fee) + " zahlen", "/werkstatt abgeben konto " + code, fmt(fee) + " vom Konto", ChatFormatting.GREEN));
        }
        if (MarktRuntime.config().stalls.allowCash) {
            row.append(" ").append(WerkstattTexte.button("bar", "/werkstatt abgeben bar " + code, fmt(fee) + " in bar", ChatFormatting.DARK_GREEN));
        }
        row.append(" ").append(WerkstattTexte.button("Abbrechen", "/werkstatt liste", "Nichts abgeben", ChatFormatting.GRAY));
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
        WerkstattConfig c = cfg();
        if (c.onlyAtNpc && !nearNpc(p)) {
            out.fail("Abgeben geht nur bei mir " + WerkstattTexte.place() + ".");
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
        t.append(WerkstattTexte.itemName(taken, a.itemId)).append((marke ? " gegen eine Werkstattmarke" + (k.marken > 0 ? " (noch " + k.marken + ")" : "")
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
            out.fail("Abholen geht nur bei mir " + WerkstattTexte.place() + ".");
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
            ItemStack s = WerkstattTexte.stack(a);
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
            t.append(WerkstattTexte.itemName(s, a.itemId)).append(a.returned ? " (unverändert zurück)." : " – wie neu.");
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
        WerkstattConfig c = cfg();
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
            UUID id = Uuids.parse(e.getKey());
            if (id == null) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            boolean joined = JOINED.remove(id);
            if (k.markenNeu > 0) {
                NPC.say(p, Component.literal("Für deine " + (k.markenNeu == 1 ? "Schicht habe ich dir eine Werkstattmarke" : "Schichten habe ich dir "
                        + k.markenNeu + " Werkstattmarken") + " gutgeschrieben (jetzt " + k.marken + ").").withStyle(ChatFormatting.AQUA));
                k.markenNeu = 0;
                MarktRuntime.markDirty();
            }
            for (Werkstatt.Auftrag a : joined ? Werkstatt.ready(k, now) : Werkstatt.due(k, now)) {
                p.sendSystemMessage(NPC.prefix().append(WerkstattTexte.readyText(a)).append(" ")
                        .append(WerkstattTexte.button("Abholen", "/werkstatt abholen", "Bei " + cfg().npc + " abholen", ChatFormatting.AQUA)));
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
        p.sendSystemMessage(NPC.prefix().append(Component.literal(ready.size() == 1 ? "Ein Teil aus der Werkstatt ist fertig. "
                : ready.size() + " Teile aus der Werkstatt sind fertig. ").withStyle(ChatFormatting.YELLOW))
                .append(WerkstattTexte.button("Abholen", "/werkstatt abholen", "Fertige Teile mitnehmen", ChatFormatting.AQUA)));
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

}
