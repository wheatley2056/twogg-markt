package de.twogg.markt.server;

import de.twogg.economy.api.Economy;
import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.TierheimConfig;
import de.twogg.markt.core.Restock;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.security.SecureRandom;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Brandts Tierheim (seit 0.6.1.s2). Seit 0.7.0 im Reiter „Tierheim“ von Brandts Fenster ({@link BrandtService},
 * {@link #info}, {@link #buyFromWindow}); Clients vor 0.7.0 bekommen weiter das Chat-Menü. Der Storyteller-NPC öffnet es
 * mit {@code markt tierheim oeffnen {player}}; im Chat wählt der
 * Spieler Art und Aussehen, tippt den Namen ({@code /tierheim name <schlüssel> <name>}, per Klick vorgefüllt) und
 * bestätigt. Jeder Schritt hat einen eigenen Einmal-Schlüssel mit Ablauf ({@code tierheim.offerSeconds}) und gilt nur
 * höchstens 8 Blöcke von der Stelle, an der Brandt angesprochen wurde ({@code tierheim.onlyAtNpc}).
 * <p>
 * Erst wird alles vorbereitet (Tier erzeugt, freier Platz gesucht, Eimer gebaut), dann abgebucht, dann erscheint das
 * Tier – scheitert das, wird zurückgebucht. Haustiere tragen die Tags {@code twogg_markt.haustier:<uuid>} und
 * {@code twogg_markt.tier:<id>}; Fremde (keine Admins) können sie nicht verletzen, anleinen, reiten oder sonst benutzen.
 */
public final class TierheimService {
    private TierheimService() {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int RANGE = 8;
    /** Offener Schritt je Spieler (höchstens einer). */
    private static final Tierheim.OfferBook OFFERS = new Tierheim.OfferBook();
    static final Map<UUID, Long> LAST_HINT = new HashMap<>();

    public enum Mode { KONTO, BAR }

    static TierheimConfig cfg() {
        return MarktRuntime.config().tierheim;
    }

    public static boolean enabled() {
        return MarktRuntime.running() && cfg().enabled;
    }

    static Tierheim.Halter halter(ServerPlayer p) {
        Tierheim.Halter h = MarktRuntime.data().tierheim.computeIfAbsent(p.getUUID().toString(), x -> new Tierheim.Halter());
        h.name = p.getGameProfile().name();
        return h;
    }

    static Tierheim.Halter find(UUID id) {
        return MarktRuntime.data().tierheim.get(id.toString());
    }

    private static ZoneId zone() {
        return Restock.zone(cfg().zone);
    }

    private static DayOfWeek startDay() {
        return Tierheim.parseDay(cfg().weekStart);
    }

    private static LocalTime startTime() {
        return Restock.time(cfg().weekTime, LocalTime.of(5, 0));
    }

    /** Schlüssel der laufenden Woche. */
    public static String week() {
        return Tierheim.weekKey(MarktRuntime.now(), startDay(), startTime(), zone());
    }

    static String nextWeekText() {
        return Tierheim.when(Tierheim.nextWeek(MarktRuntime.now(), startDay(), startTime(), zone()), zone());
    }

    static long price(Art a) {
        return Tierheim.tenths(cfg().art(a).price);
    }

    static String label(Art a) {
        String n = cfg().art(a).name;
        return n == null || n.isBlank() ? a.label : n;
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

    // ------------------------------------------------------------------ bei Brandt

    static boolean nearNpc(ServerPlayer p) {
        if (!cfg().onlyAtNpc) return true;
        GlobalPos at = WerkstattService.npcAt(p.getUUID());
        if (at == null || !p.level().dimension().equals(at.dimension())) return false;
        BlockPos pos = at.pos();
        return p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= RANGE * RANGE;
    }

    public static void forget(UUID id) {
        OFFERS.remove(id.toString());
        LAST_HINT.remove(id);
    }

    /** Neuer Einmal-Schlüssel (Basis 36, zufällig). */
    private static String token() {
        return Long.toString(RANDOM.nextLong() & Long.MAX_VALUE, 36);
    }

    /** Offener Schritt des Spielers (für Tests und Admin-Anzeigen). */
    public static Tierheim.Offer offer(UUID id) {
        return OFFERS.get(id.toString());
    }

    /** Warum der Spieler gerade nicht adoptieren darf, sonst {@code null}. */
    static String blocker(ServerPlayer p) {
        TierheimConfig c = cfg();
        Tierheim.Halter h = find(p.getUUID());
        Tierheim.Block b = Tierheim.blocker(h, week(), c.perWeek, c.maxPets);
        if (b == Tierheim.Block.FULL) {
            return "Du hast schon " + h.tiere.size() + " Haustiere – mehr als " + c.maxPets + " gebe ich niemandem mit. Kümmere dich erst um die, die du hast.";
        }
        if (b == Tierheim.Block.WEEK) {
            return (c.perWeek == 1 ? "Diese Woche hast du schon ein Tier mitgenommen." : "Diese Woche hast du schon " + c.perWeek + " Tiere mitgenommen.")
                    + " Komm ab " + nextWeekText() + " wieder.";
        }
        return null;
    }

    /** {@code markt tierheim oeffnen <spieler>}: Brandt begrüßt und zeigt die Tiere. */
    public static String open(ServerPlayer p) {
        if (!enabled()) return "Brandts Tierheim ist abgeschaltet (tierheim.enabled).";
        WerkstattService.atNpc(p);
        Pay.settle(p);
        OFFERS.remove(p.getUUID().toString());
        TierheimTexte.menu(p, true);
        return null;
    }

    // ------------------------------------------------------------------ Schritte

    /** Gemeinsame Prüfungen vor jedem Schritt. @return Fehlertext oder {@code null} */
    private static String check(ServerPlayer p, Art a) {
        if (!enabled()) return "Das Tierheim ist gerade geschlossen.";
        if (a == null || !cfg().art(a).enabled) return "Dieses Tier habe ich gerade nicht.";
        String b = blocker(p);
        if (b != null) return b;
        if (a.bucket() && p.getInventory().getFreeSlot() < 0) return "Der Axolotl kommt im Eimer – mach erst einen Platz im Inventar frei.";
        return null;
    }

    /** {@code /tierheim art <art>}: Aussehen wählen. */
    public static void choose(ServerPlayer p, String artKey) {
        Art a = Art.of(artKey);
        String err = check(p, a);
        if (err != null) {
            NPC.fail(p, err);
            return;
        }
        NPC.say(p, TierheimTexte.what(a, null) + " – " + (a.genus == Tierheim.Genus.F ? "welches " + a.look + " soll sie haben?" : "welches " + a.look + " soll er haben?")
                .replace("welches Farbe", "welche Farbe"));
        MutableComponent row = Component.literal(" ");
        boolean first = true;
        for (Variante v : a.varianten) {
            if (!first) row.append(" ");
            first = false;
            row.append(WerkstattTexte.button(v.label(), "/tierheim aussehen " + a.key + " " + v.key(), TierheimTexte.what(a, v) + " – " + fmt(price(a)), ChatFormatting.AQUA));
        }
        row.append(" ").append(WerkstattTexte.button("Zurück", "/tierheim", "Andere Tierart", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
        if (cfg().onlyAtNpc && !nearNpc(p)) NPC.fail(p, "Aussuchen kannst du nur bei mir – sprich mich an.");
    }

    /** {@code /tierheim aussehen <art> <variante>}: Tier vormerken, nach dem Namen fragen. */
    public static void look(ServerPlayer p, String artKey, String varKey) {
        Art a = Art.of(artKey);
        String err = check(p, a);
        if (err != null) {
            NPC.fail(p, err);
            return;
        }
        Variante v = a.variante(varKey);
        if (v == null) {
            NPC.fail(p, "Das Aussehen kenne ich nicht.");
            choose(p, a.key);
            return;
        }
        TierheimConfig c = cfg();
        GlobalPos at = WerkstattService.npcAt(p.getUUID());
        if (c.onlyAtNpc && (at == null || !nearNpc(p))) {
            NPC.fail(p, "Aussuchen kannst du nur bei mir – sprich mich an.");
            return;
        }
        String dim = at == null ? p.level().dimension().identifier().toString() : at.dimension().identifier().toString();
        Vec3 pos = at == null ? p.position() : Vec3.atCenterOf(at.pos());
        String tok = token();
        OFFERS.put(p.getUUID().toString(), new Tierheim.Offer(tok, MarktRuntime.now() + c.offerSeconds * 1000L, dim, pos.x, pos.y, pos.z, a, v, null));
        NPC.say(p, TierheimTexte.what(a, v) + ". Wie soll " + (a.genus == Tierheim.Genus.F ? "sie" : "er") + " heißen?");
        p.sendSystemMessage(Component.literal(" ").append(namePrompt(tok))
                .append(" ").append(WerkstattTexte.button("Zurück", "/tierheim art " + a.key, "Anderes Aussehen", ChatFormatting.GRAY)));
    }

    private static MutableComponent namePrompt(String tok) {
        return TierheimTexte.suggest("Namen eingeben", "/tierheim name " + tok + " ",
                "Klick, dann den Namen in die Chatzeile tippen und Enter.\nHöchstens " + Tierheim.MAX_NAME + " Zeichen: Buchstaben, Ziffern, Leerzeichen, - und '");
    }

    /**
     * Schlüssel prüfen ({@code consume}: verbrauchen); bei Fehler meldet Brandt sich, ein abgelaufener oder zu weit
     * entfernter Schritt ist weg. @return gültiges Angebot oder {@code null}
     */
    private static Tierheim.Offer valid(ServerPlayer p, String tok, boolean consume) {
        boolean open = OFFERS.get(p.getUUID().toString()) != null;
        Tierheim.Use u = OFFERS.use(p.getUUID().toString(), tok, MarktRuntime.now(), p.level().dimension().identifier().toString(),
                p.getX(), p.getY(), p.getZ(), cfg().onlyAtNpc ? RANGE : 0, consume);
        if (u.problem() == null) return u.offer();
        switch (u.problem()) {
            case INVALID -> NPC.fail(p, "Dieser Knopf gilt nicht (mehr). " + (open ? "Nimm den neuesten." : "Sprich mich noch einmal an."));
            case EXPIRED -> NPC.fail(p, "Das hat zu lange gedauert – such dir das Tier noch einmal aus.");
            case FAR -> NPC.fail(p, "Komm wieder zu mir, dann suchen wir das Tier zusammen aus.");
        }
        return null;
    }

    /** {@code /tierheim name <schlüssel> <name>}: Namen prüfen, Preis nennen, Knöpfe zum Bezahlen. */
    public static void name(ServerPlayer p, String tok, String raw) {
        Tierheim.Offer o = valid(p, tok, false);
        if (o == null) return;
        String err = check(p, o.art());
        if (err != null) {
            OFFERS.remove(p.getUUID().toString());
            NPC.fail(p, err);
            return;
        }
        String problem = Tierheim.nameProblem(raw);
        if (problem != null) {
            NPC.fail(p, problem);
            p.sendSystemMessage(Component.literal(" ").append(namePrompt(o.token())));
            return;
        }
        String name = Tierheim.cleanName(raw);
        String next = token();
        Tierheim.Offer named = o.withName(next, MarktRuntime.now() + cfg().offerSeconds * 1000L, name);
        OFFERS.put(p.getUUID().toString(), named);
        long price = price(o.art());
        NPC.say(p, TierheimTexte.what(o.art(), o.variante()) + ", namens „" + name + "“ – " + fmt(price) + ".");
        MutableComponent row = Component.literal(" ");
        row.append(WerkstattTexte.button("Konto", "/tierheim kaufen " + next + " konto", fmt(price) + " vom Konto", ChatFormatting.GREEN));
        if (MarktRuntime.config().stalls.allowCash) {
            row.append(" ").append(WerkstattTexte.button("bar", "/tierheim kaufen " + next + " bar", fmt(price) + " in bar", ChatFormatting.DARK_GREEN));
        }
        row.append(" ").append(TierheimTexte.suggest("Anderer Name", "/tierheim name " + next + " ", "Anderen Namen eintippen"));
        row.append(" ").append(WerkstattTexte.button("Abbrechen", "/tierheim abbrechen " + next, "Doch kein Tier", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
    }

    /** {@code /tierheim abbrechen [schlüssel]}. */
    public static void cancel(ServerPlayer p, String tok) {
        Tierheim.Offer o = OFFERS.get(p.getUUID().toString());
        if (o != null && (tok == null || o.token().equals(tok))) OFFERS.remove(p.getUUID().toString());
        NPC.say(p, "Schade. Die Tiere warten hier – vielleicht ein andermal.");
    }

    // ------------------------------------------------------------------ Kauf

    /**
     * {@code /tierheim kaufen <schlüssel> konto|bar}: alles prüfen, vorbereiten, abbuchen, Tier erscheinen lassen
     * (scheitert es: zurückbuchen). @return {@code true} bei Erfolg
     */
    public static boolean buy(ServerPlayer p, String tok, Mode mode) {
        Tierheim.Offer o = valid(p, tok, true);   // Einmal-Schlüssel: gilt nur für einen Klick
        if (o == null) return false;
        if (o.name() == null) {
            NPC.fail(p, "Erst einen Namen, dann bezahlen.");
            return false;
        }
        return buy(p, o.art(), o.variante(), o.name(), mode, chat(p));
    }

    /**
     * Kauf aus Brandts Fenster (seit 0.7.0): Art, Aussehen und Name kommen vom Client – alles wird hier neu geprüft
     * (Art angeboten, Aussehen bekannt, Name erlaubt, Wochen- und Tierlimit, bei Brandt, Preis aus der Config).
     */
    static boolean buyFromWindow(ServerPlayer p, String artKey, String varKey, String rawName, Mode mode, Reply out) {
        Art a = Art.of(artKey);
        String err = check(p, a);
        if (err != null) {
            out.fail(err);
            return false;
        }
        Variante v = a.variante(varKey);
        if (v == null) {
            out.fail("Such dir erst aus, wie " + (a.genus == Tierheim.Genus.F ? "sie" : "er") + " aussehen soll.");
            return false;
        }
        String problem = Tierheim.nameProblem(rawName);
        if (problem != null) {
            out.fail(problem);
            return false;
        }
        if (cfg().onlyAtNpc && !nearNpc(p)) {
            out.fail("Aussuchen kannst du nur bei mir – sprich mich an.");
            return false;
        }
        OFFERS.remove(p.getUUID().toString());   // ein offener Chat-Schritt gilt danach nicht mehr
        return buy(p, a, v, Tierheim.cleanName(rawName), mode, out);
    }

    /** Gemeinsamer Kauf (Chat-Knopf oder Fenster): prüfen, vorbereiten, abbuchen, Tier erscheinen lassen. */
    private static boolean buy(ServerPlayer p, Art a, Variante v, String petName, Mode mode, Reply out) {
        String err = check(p, a);
        if (err != null) {
            out.fail(err);
            return false;
        }
        if (!Economy.available()) {
            out.fail("Die Bank ist gerade geschlossen.");
            return false;
        }
        ServerLevel level = p.level();
        String id = "t" + MarktRuntime.data().nextPet;
        long price = price(a);
        Mob mob = null;
        ItemStack bucket = ItemStack.EMPTY;
        try {
            if (a.bucket()) bucket = TierheimTiere.bucket(p, v, petName, id);
            else {
                mob = TierheimTiere.create(level, p, a, v, petName, id);
                if (mob == null) {
                    out.fail("Hier ist kein Platz für " + (a.genus == Tierheim.Genus.F ? "sie" : "ihn") + " – stell dich auf freien Boden, ohne Wasser und Mauern ringsum, und versuch es noch einmal.");
                    return false;
                }
            }
        } catch (RuntimeException e) {
            TwoggMarkt.LOGGER.error("Tierheim: {} {} für {} nicht vorbereitet", a.key, v.key(), p.getGameProfile().name(), e);
            out.fail("Da ist etwas schiefgegangen – es wurde nichts abgebucht.");
            return false;
        }
        boolean cash = mode == Mode.BAR && MarktRuntime.config().stalls.allowCash;
        String reason = "Tierheim: " + label(a) + " „" + petName + "“";
        TxResult tx = Pay.charge(p, price, cash, "markt:tierheim", reason);
        if (!tx.ok()) {
            out.fail(tx.message());
            return false;
        }
        String entity;
        boolean placed;
        try {
            if (mob != null) {
                placed = level.addFreshEntity(mob);
                if (placed && a.leashed() && mob instanceof Leashable l) l.setLeashedTo(p, true);
                entity = mob.getUUID().toString();
            } else {
                placed = p.getInventory().add(bucket) && bucket.isEmpty();
                entity = "";
            }
        } catch (RuntimeException e) {
            TwoggMarkt.LOGGER.error("Tierheim: {} für {} nicht erschienen", a.key, p.getGameProfile().name(), e);
            if (mob != null && !mob.isRemoved()) mob.discard();
            placed = false;
            entity = "";
        }
        if (!placed) {
            if (price > 0) Pay.payout(p, price, cash, "markt:tierheim", "Tierheim: Erstattung");
            out.fail("Das Tier ist mir entwischt – du bekommst " + fmt(price) + " zurück. Versuch es gleich noch einmal.");
            return false;
        }
        Tierheim.Halter h = halter(p);
        MarktRuntime.data().nextPet++;
        h.add(week(), new Tierheim.Tier(id, a, v, petName, entity, MarktRuntime.now(), price));
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
        WerkstattService.persist(p);
        TwoggMarkt.LOGGER.info("Tierheim: {} adoptiert {} ({}) „{}“ für {} – {}", p.getGameProfile().name(), a.key, v.key(), petName, fmt(price), id);
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        String pron = a.genus.accusative;
        String text = switch (a) {
            case AXOLOTL -> "Hier ist " + petName + " – er schwimmt im Eimer in deinem Inventar. Kipp ihn ins Wasser, an Land trocknet ein Axolotl aus.";
            case FROSCH, HASE -> "Hier ist " + petName + ". Ich hab " + pron + " dir an die Leine gelegt – die Leine schenk ich dir. Pass gut auf " + pron + " auf!";
            default -> "Hier ist " + petName + ". " + a.genus.nominative + " folgt dir jetzt – Rechtsklick, und " + (a.genus == Tierheim.Genus.F ? "sie" : "er")
                    + " setzt sich. Pass gut auf " + pron + " auf!";
        };
        out.ok(Component.literal(text).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    // ------------------------------------------------------------------ Fenster (seit 0.7.0)

    /** Reiter „Tierheim“ in Brandts Fenster. */
    static de.twogg.markt.net.Views.TierheimInfo info(ServerPlayer p) {
        TierheimConfig c = cfg();
        var out = new de.twogg.markt.net.Views.TierheimInfo();
        Tierheim.Halter h = find(p.getUUID());
        out.pets = h == null ? 0 : h.tiere.size();
        out.maxPets = c.maxPets;
        out.perWeek = c.perWeek;
        out.left = Tierheim.left(h, week(), c.perWeek);
        if (h != null) for (Tierheim.Tier t : h.tiere) out.petNames.add(t.name + " (" + t.describe() + ")");
        String b = blocker(p);
        out.blocker = b == null ? "" : b;
        out.next = nextWeekText();
        for (Art a : Art.values()) {
            if (!c.art(a).enabled) continue;
            var l = new de.twogg.markt.net.Views.ArtLine();
            l.key = a.key;
            l.label = label(a);
            l.price = price(a);
            l.hint = TierheimTexte.hoverText(a);
            l.look = a.look;
            l.female = a.genus == Tierheim.Genus.F;
            for (Variante v : a.varianten) {
                var vl = new de.twogg.markt.net.Views.VarLine();
                vl.key = v.key();
                vl.label = v.label();
                l.varianten.add(vl);
            }
            out.arten.add(l);
        }
        return out;
    }

}
