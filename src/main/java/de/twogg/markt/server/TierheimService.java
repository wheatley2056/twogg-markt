package de.twogg.markt.server;

import de.twogg.economy.api.Economy;
import de.twogg.economy.core.TxResult;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.Restock;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import java.security.SecureRandom;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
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
    private static final Map<UUID, Long> LAST_HINT = new HashMap<>();

    public enum Mode { KONTO, BAR }

    static MarktConfig.Tierheim cfg() {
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

    private static String nextWeekText() {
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

    private static Reply chat(ServerPlayer p) {
        return new Reply() {
            @Override
            public void ok(Component text) {
                say(p, text);
            }

            @Override
            public void fail(String text) {
                TierheimService.fail(p, text);
            }
        };
    }

    /** Antworten in Brandts Fenster (Fußzeile); Erfolge zusätzlich im Chat. */
    static Reply.Window window(ServerPlayer p) {
        return new Reply.Window(text -> say(p, text));
    }

    private static String fmt(long tenths) {
        return MarktRuntime.fmt(tenths);
    }

    /** „[Namen eingeben]“: füllt die Chatzeile vor, der Spieler tippt nur noch den Namen. */
    private static MutableComponent suggest(String label, String command, String hint) {
        return Component.literal("[" + label + "]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.SuggestCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint))));
    }

    /** „Eine Katze, schwarz“. */
    private static String what(Art a, Variante v) {
        return a.genus.article + " " + label(a) + (v == null ? "" : ", " + v.label());
    }

    // ------------------------------------------------------------------ bei Brandt

    private static boolean nearNpc(ServerPlayer p) {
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
    private static String blocker(ServerPlayer p) {
        MarktConfig.Tierheim c = cfg();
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

    // ------------------------------------------------------------------ Übersicht

    /** {@code markt tierheim oeffnen <spieler>}: Brandt begrüßt und zeigt die Tiere. */
    public static String open(ServerPlayer p) {
        if (!enabled()) return "Brandts Tierheim ist abgeschaltet (tierheim.enabled).";
        WerkstattService.atNpc(p);
        Pay.settle(p);
        OFFERS.remove(p.getUUID().toString());
        menu(p, true);
        return null;
    }

    /** Übersicht im Chat. {@code intro}: mit Begrüßung (vom NPC geöffnet). */
    public static void menu(ServerPlayer p, boolean intro) {
        if (!enabled()) {
            p.sendSystemMessage(Component.literal("Das Tierheim ist gerade geschlossen.").withStyle(ChatFormatting.GRAY));
            return;
        }
        MarktConfig.Tierheim c = cfg();
        Tierheim.Halter h = find(p.getUUID());
        p.sendSystemMessage(Component.literal("— " + c.npc + "s Tierheim —").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (intro) {
            say(p, "Hier warten ein paar Tiere auf ein Zuhause. Such dir eins aus – " + (c.perWeek == 1 ? "eins pro Woche" : c.perWeek + " pro Woche")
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
        int left = Tierheim.left(h, week(), c.perWeek);
        if (Tierheim.blocker(h, week(), c.perWeek, c.maxPets) != Tierheim.Block.FULL) p.sendSystemMessage(Component.literal(left > 0 ? " Diese Woche: noch " + left + (left == 1 ? " Adoption" : " Adoptionen") + " frei."
                : " Diese Woche schon adoptiert – nächste Adoption ab " + nextWeekText() + ".").withStyle(left > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        String block = blocker(p);
        MutableComponent row = Component.literal(" ");
        boolean any = false;
        for (Art a : Art.values()) {
            if (!c.art(a).enabled) continue;
            if (any) row.append(" ");
            any = true;
            String hint = label(a) + " – " + fmt(price(a)) + "\n" + hoverText(a);
            ChatFormatting color = block == null ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY;
            row.append(WerkstattService.button(label(a) + " – " + fmt(price(a)), "/tierheim art " + a.key, hint, color));
        }
        if (!any) row.append(Component.literal("Gerade kein Tier da.").withStyle(ChatFormatting.GRAY));
        p.sendSystemMessage(row);
        if (block != null) p.sendSystemMessage(Component.literal(" " + block).withStyle(ChatFormatting.GRAY));
        else if (c.onlyAtNpc && !nearNpc(p)) {
            p.sendSystemMessage(Component.literal(" Adoptieren nur bei " + c.npc + " – sprich ihn an.").withStyle(ChatFormatting.GRAY));
        }
    }

    private static String hoverText(Art a) {
        if (a.tamable) return "Gezähmt – folgt dir, setzt sich auf Befehl (Rechtsklick).";
        if (a.leashed()) return "Kommt an der Leine (die schenkt Brandt dir dazu).";
        return "Kommt im Eimer – kipp ihn ins Wasser, an Land trocknet er aus.";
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
            fail(p, err);
            return;
        }
        say(p, what(a, null) + " – " + (a.genus == Tierheim.Genus.F ? "welches " + a.look + " soll sie haben?" : "welches " + a.look + " soll er haben?")
                .replace("welches Farbe", "welche Farbe"));
        MutableComponent row = Component.literal(" ");
        boolean first = true;
        for (Variante v : a.varianten) {
            if (!first) row.append(" ");
            first = false;
            row.append(WerkstattService.button(v.label(), "/tierheim aussehen " + a.key + " " + v.key(), what(a, v) + " – " + fmt(price(a)), ChatFormatting.AQUA));
        }
        row.append(" ").append(WerkstattService.button("Zurück", "/tierheim", "Andere Tierart", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
        if (cfg().onlyAtNpc && !nearNpc(p)) fail(p, "Aussuchen kannst du nur bei mir – sprich mich an.");
    }

    /** {@code /tierheim aussehen <art> <variante>}: Tier vormerken, nach dem Namen fragen. */
    public static void look(ServerPlayer p, String artKey, String varKey) {
        Art a = Art.of(artKey);
        String err = check(p, a);
        if (err != null) {
            fail(p, err);
            return;
        }
        Variante v = a.variante(varKey);
        if (v == null) {
            fail(p, "Das Aussehen kenne ich nicht.");
            choose(p, a.key);
            return;
        }
        MarktConfig.Tierheim c = cfg();
        GlobalPos at = WerkstattService.npcAt(p.getUUID());
        if (c.onlyAtNpc && (at == null || !nearNpc(p))) {
            fail(p, "Aussuchen kannst du nur bei mir – sprich mich an.");
            return;
        }
        String dim = at == null ? p.level().dimension().identifier().toString() : at.dimension().identifier().toString();
        Vec3 pos = at == null ? p.position() : Vec3.atCenterOf(at.pos());
        String tok = token();
        OFFERS.put(p.getUUID().toString(), new Tierheim.Offer(tok, MarktRuntime.now() + c.offerSeconds * 1000L, dim, pos.x, pos.y, pos.z, a, v, null));
        say(p, what(a, v) + ". Wie soll " + (a.genus == Tierheim.Genus.F ? "sie" : "er") + " heißen?");
        p.sendSystemMessage(Component.literal(" ").append(namePrompt(tok))
                .append(" ").append(WerkstattService.button("Zurück", "/tierheim art " + a.key, "Anderes Aussehen", ChatFormatting.GRAY)));
    }

    private static MutableComponent namePrompt(String tok) {
        return suggest("Namen eingeben", "/tierheim name " + tok + " ",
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
            case INVALID -> fail(p, "Dieser Knopf gilt nicht (mehr). " + (open ? "Nimm den neuesten." : "Sprich mich noch einmal an."));
            case EXPIRED -> fail(p, "Das hat zu lange gedauert – such dir das Tier noch einmal aus.");
            case FAR -> fail(p, "Komm wieder zu mir, dann suchen wir das Tier zusammen aus.");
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
            fail(p, err);
            return;
        }
        String problem = Tierheim.nameProblem(raw);
        if (problem != null) {
            fail(p, problem);
            p.sendSystemMessage(Component.literal(" ").append(namePrompt(o.token())));
            return;
        }
        String name = Tierheim.cleanName(raw);
        String next = token();
        Tierheim.Offer named = o.withName(next, MarktRuntime.now() + cfg().offerSeconds * 1000L, name);
        OFFERS.put(p.getUUID().toString(), named);
        long price = price(o.art());
        say(p, what(o.art(), o.variante()) + ", namens „" + name + "“ – " + fmt(price) + ".");
        MutableComponent row = Component.literal(" ");
        row.append(WerkstattService.button("Konto", "/tierheim kaufen " + next + " konto", fmt(price) + " vom Konto", ChatFormatting.GREEN));
        if (MarktRuntime.config().stalls.allowCash) {
            row.append(" ").append(WerkstattService.button("bar", "/tierheim kaufen " + next + " bar", fmt(price) + " in bar", ChatFormatting.DARK_GREEN));
        }
        row.append(" ").append(suggest("Anderer Name", "/tierheim name " + next + " ", "Anderen Namen eintippen"));
        row.append(" ").append(WerkstattService.button("Abbrechen", "/tierheim abbrechen " + next, "Doch kein Tier", ChatFormatting.GRAY));
        p.sendSystemMessage(row);
    }

    /** {@code /tierheim abbrechen [schlüssel]}. */
    public static void cancel(ServerPlayer p, String tok) {
        Tierheim.Offer o = OFFERS.get(p.getUUID().toString());
        if (o != null && (tok == null || o.token().equals(tok))) OFFERS.remove(p.getUUID().toString());
        say(p, "Schade. Die Tiere warten hier – vielleicht ein andermal.");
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
            fail(p, "Erst einen Namen, dann bezahlen.");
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
            if (a.bucket()) bucket = bucket(p, v, petName, id);
            else {
                mob = create(level, p, a, v, petName, id);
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

    // ------------------------------------------------------------------ Tiere erzeugen

    private static <T> Holder<T> holder(ServerLevel level, ResourceKey<Registry<T>> reg, String path) {
        return level.registryAccess().lookupOrThrow(reg).get(ResourceKey.create(reg, Identifier.withDefaultNamespace(path)))
                .orElseThrow(() -> new IllegalStateException("Variante fehlt: " + reg.identifier() + " " + path));
    }

    private static <E extends Enum<E> & net.minecraft.util.StringRepresentable> E byName(E[] values, String name) {
        for (E e : values) if (e.getSerializedName().equals(name)) return e;
        throw new IllegalStateException("Variante fehlt: " + name);
    }

    private static EntityType<? extends Mob> type(Art a) {
        return switch (a) {
            case KATZE -> EntityType.CAT;
            case HUND -> EntityType.WOLF;
            case PAPAGEI -> EntityType.PARROT;
            case FROSCH -> EntityType.FROG;
            case HASE -> EntityType.RABBIT;
            case AXOLOTL -> EntityType.AXOLOTL;
        };
    }

    /** Tier fertig machen (noch nicht in der Welt) und auf einen freien Platz neben dem Spieler stellen; kein Platz: {@code null}. */
    static Mob create(ServerLevel level, ServerPlayer p, Art a, Variante v, String name, String id) {
        Mob mob = type(a).create(level, EntitySpawnReason.COMMAND);
        if (mob == null) return null;
        BlockPos spot = spot(level, p, mob);
        if (spot == null) return null;
        mob.snapTo(spot.getBottomCenter(), p.getYRot() + 180f, 0f);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.COMMAND, null);
        if (mob instanceof AgeableMob am) am.setAge(0);   // kein Jungtier
        switch (a) {
            case KATZE -> mob.setComponent(DataComponents.CAT_VARIANT, holder(level, Registries.CAT_VARIANT, v.mc()));
            case HUND -> mob.setComponent(DataComponents.WOLF_VARIANT, holder(level, Registries.WOLF_VARIANT, v.mc()));
            case PAPAGEI -> mob.setComponent(DataComponents.PARROT_VARIANT, byName(Parrot.Variant.values(), v.mc()));
            case FROSCH -> mob.setComponent(DataComponents.FROG_VARIANT, holder(level, Registries.FROG_VARIANT, v.mc()));
            case HASE -> mob.setComponent(DataComponents.RABBIT_VARIANT, byName(Rabbit.Variant.values(), v.mc()));
            case AXOLOTL -> mob.setComponent(DataComponents.AXOLOTL_VARIANT, byName(Axolotl.Variant.values(), v.mc()));
        }
        mob.setCustomName(Component.literal(name));
        mob.setPersistenceRequired();
        mob.addTag(Tierheim.OWNER_TAG + p.getUUID());
        mob.addTag(Tierheim.PET_TAG + id);
        if (mob instanceof TamableAnimal t) {
            t.tame(p);
            t.setOrderedToSit(false);
            t.setInSittingPose(false);
        }
        mob.setHealth(mob.getMaxHealth());
        return mob;
    }

    /**
     * Freier Boden neben dem Spieler: fester Block darunter, Platz für das Tier, kein Wasser/keine Lava, kein Feuer o. Ä.
     * Bevorzugt vor dem Spieler (er sieht das Tier gleich), höchstens 3 Blöcke weit und 2 hoch/tief.
     */
    static BlockPos spot(ServerLevel level, ServerPlayer p, Mob mob) {
        BlockPos base = p.blockPosition();
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 front = p.position().add(look.x * 1.6, 0, look.z * 1.6);
        List<BlockPos> cands = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = -2; dy <= 2; dy++) cands.add(base.offset(dx, dy, dz));
            }
        }
        cands.sort(Comparator.comparingDouble((BlockPos b) -> Math.abs(b.getY() - base.getY()) * 2.0 + b.getBottomCenter().distanceTo(front)));
        for (BlockPos pos : cands) {
            if (!level.getWorldBorder().isWithinBounds(pos)) continue;
            BlockPos below = pos.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
            mob.snapTo(pos.getBottomCenter(), 0f, 0f);
            if (!level.noCollision(mob, mob.getBoundingBox()) || level.containsAnyLiquid(mob.getBoundingBox())) continue;
            if (mob.getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(mob, pos)) < 0) continue;
            return pos;
        }
        return null;
    }

    /** Axolotl-Eimer mit Name, Aussehen und Besitzer (in den Eimer-Daten, übersteht das Auskippen). */
    static ItemStack bucket(ServerPlayer p, Variante v, String name, String id) {
        ItemStack s = new ItemStack(Items.AXOLOTL_BUCKET);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.AXOLOTL_VARIANT, byName(Axolotl.Variant.values(), v.mc()));
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Axolotl, " + v.label() + " – aus " + cfg().npc + "s Tierheim")
                .withStyle(s2 -> s2.withItalic(false).withColor(ChatFormatting.GRAY)))));
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, s, tag -> {
            tag.putInt("Age", 0);
            CompoundTag own = new CompoundTag();
            own.putString("owner", p.getUUID().toString());
            own.putString("id", id);
            tag.put(Tierheim.BUCKET_KEY, own);
        });
        return s;
    }

    /** Mixin {@code AxolotlBucketMixin}: beim Einfangen Besitzer und Kennung in den Eimer schreiben. */
    public static void bucketSave(Mob mob, ItemStack bucket) {
        String owner = Tierheim.ownerFromTags(mob.entityTags());
        String id = Tierheim.petFromTags(mob.entityTags());
        if (owner == null || id == null) return;
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            CompoundTag own = new CompoundTag();
            own.putString("owner", owner);
            own.putString("id", id);
            tag.put(Tierheim.BUCKET_KEY, own);
        });
    }

    /** Mixin {@code AxolotlBucketMixin}: beim Auskippen Besitzer und Kennung wieder ans Tier hängen. */
    public static void bucketLoad(Mob mob, CompoundTag tag) {
        CompoundTag own = tag.getCompound(Tierheim.BUCKET_KEY).orElse(null);
        if (own == null) return;
        String owner = own.getStringOr("owner", "");
        String id = own.getStringOr("id", "");
        if (owner.isEmpty() || id.isEmpty()) return;
        mob.addTag(Tierheim.OWNER_TAG + owner);
        mob.addTag(Tierheim.PET_TAG + id);
        mob.setPersistenceRequired();
        if (!MarktRuntime.running()) return;
        Tierheim.Halter h = MarktRuntime.data().tierheim.get(owner);
        Tierheim.Tier t = h == null ? null : h.tier(id);
        if (t != null) {
            t.entity = mob.getUUID().toString();
            MarktRuntime.markDirty();
        }
    }

    // ------------------------------------------------------------------ Schutz, Tod

    /** Besitzer eines Haustiers aus dem Tierheim, sonst {@code null}. Zähmbare: eingetragener Besitzer, sonst der Tag. */
    public static UUID owner(Entity e) {
        String tag = Tierheim.ownerFromTags(e.entityTags());
        if (tag == null) return null;
        if (e instanceof TamableAnimal t && t.getOwnerReference() != null) return t.getOwnerReference().getUUID();
        try {
            return UUID.fromString(tag);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Darf der Spieler das Tier anfassen (schlagen, anleinen, reiten, benutzen)? Besitzer und Admins ja, Fremde nein. */
    public static boolean mayTouch(Player player, Entity e) {
        UUID owner = owner(e);
        if (owner == null || owner.equals(player.getUUID())) return true;
        return player instanceof ServerPlayer sp && AdminService.isAdmin(sp);
    }

    public static void register() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> guard(player, entity));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> guard(player, entity));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getEntity() instanceof Player pl) || mayTouch(pl, entity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> died(entity));
    }

    private static InteractionResult guard(Player player, Entity entity) {
        if (!(player instanceof ServerPlayer sp) || mayTouch(sp, entity)) return InteractionResult.PASS;
        long now = System.currentTimeMillis();
        Long last = LAST_HINT.get(sp.getUUID());
        if (last == null || now - last > 1500) {
            LAST_HINT.put(sp.getUUID(), now);
            String owner = ownerName(owner(entity));
            sp.sendOverlayMessage(Component.literal((entity.hasCustomName() ? entity.getCustomName().getString() : "Das Tier") + " gehört "
                    + (owner == null ? "jemand anderem" : owner) + ".").withStyle(ChatFormatting.RED));
        }
        sp.containerMenu.sendAllDataToRemote();
        return InteractionResult.FAIL;
    }

    private static String ownerName(UUID id) {
        if (id == null || !MarktRuntime.running()) return null;
        Tierheim.Halter h = find(id);
        return h == null || h.name.isBlank() ? null : h.name;
    }

    /** Tod: aus der Liste streichen (zählt nicht mehr zum Limit). */
    static void died(LivingEntity e) {
        if (!MarktRuntime.running()) return;
        String owner = Tierheim.ownerFromTags(e.entityTags());
        String id = Tierheim.petFromTags(e.entityTags());
        if (owner == null || id == null) return;
        Tierheim.Halter h = MarktRuntime.data().tierheim.get(owner);
        Tierheim.Tier t = h == null ? null : h.tier(id);
        if (t == null) return;
        h.tiere.remove(t);
        MarktRuntime.saveSoon();
        TwoggMarkt.LOGGER.info("Tierheim: {} von {} ist gestorben ({}), noch {} Haustiere", t.name, h.name, id, h.tiere.size());
        var server = MarktRuntime.server();
        try {
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(owner));
            if (p != null) {
                p.sendSystemMessage(Component.literal("Dein Haustier " + t.name + " ist gestorben. Du hast jetzt " + h.tiere.size() + "/" + cfg().maxPets
                        + " Haustiere.").withStyle(ChatFormatting.GRAY));
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    // ------------------------------------------------------------------ Fenster (seit 0.7.0)

    /** Reiter „Tierheim“ in Brandts Fenster. */
    static de.twogg.markt.net.Views.TierheimInfo info(ServerPlayer p) {
        MarktConfig.Tierheim c = cfg();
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
            l.hint = hoverText(a);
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

    // ------------------------------------------------------------------ Verwaltung

    static UUID resolve(String name) {
        var server = MarktRuntime.server();
        ServerPlayer online = server == null ? null : server.getPlayerList().getPlayer(name);
        if (online != null) return online.getUUID();
        for (Map.Entry<String, Tierheim.Halter> e : MarktRuntime.data().tierheim.entrySet()) {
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
        for (Tierheim.Halter h : MarktRuntime.data().tierheim.values()) if (!h.name.isBlank()) out.add(h.name);
        return out;
    }

    /** {@code /markt tierheim admin liste [name]}. */
    public static List<Component> adminList(String name) {
        List<Component> out = new ArrayList<>();
        String wk = week();
        int pets = 0;
        for (Map.Entry<String, Tierheim.Halter> e : MarktRuntime.data().tierheim.entrySet()) {
            Tierheim.Halter h = e.getValue();
            if (name != null && !h.name.equalsIgnoreCase(name)) continue;
            if (name == null && h.tiere.isEmpty() && h.adoptedIn(wk) == 0) continue;
            MutableComponent head = Component.literal(h.name + ": " + h.tiere.size() + "/" + cfg().maxPets + " Haustiere · diese Woche "
                    + h.adoptedIn(wk) + "/" + cfg().perWeek + " · insgesamt " + h.total + " ").withStyle(ChatFormatting.GOLD);
            if (h.adoptedIn(wk) > 0) {
                head.append(WerkstattService.button("Woche zurücksetzen", "/markt tierheim admin zuruecksetzen " + h.name, "Wochenlimit freigeben", ChatFormatting.GREEN));
            }
            out.add(head);
            for (Tierheim.Tier t : h.tiere) {
                pets++;
                out.add(Component.literal("  " + t.id + " ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.literal(t.name + " – " + t.describe() + (t.entity.isEmpty() ? " (im Eimer)" : "") + " · " + fmt(t.price) + " ")
                                .withStyle(ChatFormatting.WHITE))
                        .append(WerkstattService.button("streichen", "/markt tierheim admin entfernen " + h.name + " " + t.id,
                                "Aus der Liste streichen (z. B. verloren gegangen)", ChatFormatting.RED)));
            }
        }
        out.addFirst(Component.literal("Brandts Tierheim: " + pets + " Haustiere" + (cfg().enabled ? "" : " (abgeschaltet)") + " · Woche ab " + wk));
        return out;
    }

    /** Wochenlimit eines Spielers zurücksetzen. @return Meldung */
    public static String adminReset(String name) {
        UUID id = resolve(name);
        Tierheim.Halter h = id == null ? null : find(id);
        if (h == null) return name + " hat noch nichts im Tierheim adoptiert.";
        boolean had = h.adoptedIn(week()) > 0;
        h.resetWeek();
        MarktRuntime.saveSoon();
        return had ? h.name + " darf diese Woche wieder adoptieren." : h.name + " hatte diese Woche noch nicht adoptiert.";
    }

    /** Haustier aus der Liste streichen (Tier selbst bleibt, wo es ist). @return Meldung */
    public static String adminRemove(String name, String pet) {
        UUID id = resolve(name);
        Tierheim.Halter h = id == null ? null : find(id);
        if (h == null) return name + " hat keine Haustiere aus dem Tierheim.";
        Tierheim.Tier t = h.find(pet);
        if (t == null) return h.name + " hat kein Haustier „" + pet + "“ (/markt tierheim admin liste " + h.name + ").";
        h.tiere.remove(t);
        MarktRuntime.saveSoon();
        return t.name + " (" + t.describe() + ", " + t.id + ") aus der Liste von " + h.name + " gestrichen – noch " + h.tiere.size() + " Haustiere.";
    }
}
