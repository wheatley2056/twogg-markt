package de.twogg.markt.test;

import com.mojang.authlib.GameProfile;
import de.twogg.economy.api.Economy;
import de.twogg.economy.core.Money;
import de.twogg.markt.TestHooks;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.client.LadenScreen;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.net.Views;
import de.twogg.markt.server.AdminService;
import de.twogg.markt.server.BrandtService;
import de.twogg.markt.server.Sessions;
import de.twogg.markt.server.TierheimAdmin;
import de.twogg.markt.server.TierheimService;
import de.twogg.markt.server.TierheimTexte;
import de.twogg.markt.server.TierheimTiere;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariants;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.frog.FrogVariants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Teil 1 (seit 0.7.0): Brandts Fenster, Reiter „Tierheim“ (siehe {@link #window}).
 * <p>
 * Teil 2 – alter Client ohne Reiter ({@code TestHooks.forceChat}): Brandts Tierheim (seit 0.6.1.s2) wie ein normaler Spieler (ohne Adminrechte), nur über Chat und klickbare Texte:
 * abseits von Brandt abgelehnt → NPC öffnet ({@code markt tierheim oeffnen @p}) → Katze → schwarz → Name per vorgefüllter
 * Chatzeile (falsche Namen abgelehnt) → [Konto]: Katze „Mieze“ steht neben dem Spieler, gezähmt, −20 WLC; derselbe Knopf
 * gilt kein zweites Mal → zweite Adoption in derselben Woche abgelehnt, ohne Abbuchung → Wochenwechsel: kein Platz
 * (eingemauert) bucht nichts ab, dann Frosch an der Leine mit Besitzer-Tag → Fremder kann ihn nicht verletzen, anleinen,
 * benutzen, der Besitzer schon → Wochenwechsel: Axolotl-Eimer → viertes Tier bei drei lebenden abgelehnt → Axolotl
 * auskippen und wieder einfangen (Tags bleiben) → Welt neu öffnen: Tiere und Liste noch da → Frosch stirbt: gestrichen,
 * wieder Platz → Admin-Befehle (Screenshots {@code tierheim-*}).
 */
public final class TierheimClientTest implements FabricClientGameTest {
    private static final List<Component> CHAT = new CopyOnWriteArrayList<>();

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // Seit 0.7.0.s1: Mindestabstand zwischen Aktionen aus – Tests schicken mehrere Aktionen im selben Tick
        TestHooks.reset();
        TestHooks.noActionGap = true;
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) CHAT.add(msg);
        });
        // Teil 1 (seit 0.7.0): Brandts Fenster, Reiter „Tierheim“
        window(ctx);
        // Teil 2: alter Client ohne Reiter – alles wie bisher im Chat
        TestHooks.forceChat = true;
        try {
            chat(ctx);
        } finally {
            TestHooks.forceChat = false;
        }
    }

    /**
     * Brandts Fenster: {@code markt tierheim oeffnen @p} → Reiter „Tierheim“ → Katze → schwarz → Name im Fenster tippen
     * (falscher Name: Knopf aus, gefälschte Aktion abgelehnt) → „Konto“: Katze gezähmt neben dem Spieler → Wochenlimit
     * (auch gefälschte Aktion abgelehnt) → neue Woche: Frosch an der Leine.
     */
    private void window(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule show_advancement_messages false");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Tierheim-Fenster");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Event-Schnellstart hat die Economy nicht aktiviert");
            BlockPos base = ctx.computeOnClient(mc -> mc.player.blockPosition());
            fill(sp, base.offset(-7, -1, -7), base.offset(7, -1, 7), "minecraft:grass_block");
            fill(sp, base.offset(-7, 0, -7), base.offset(7, 4, 7), "minecraft:air");
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 20");
            sp.getServer().runOnServer(s -> Economy.pay(player(s), Money.ofCoins(200), "test", "Startkapital"));
            ctx.waitTicks(20);

            // 1) NPC öffnet das Tierheim: Brandts Fenster, Reiter „Tierheim“
            sp.getServer().runCommand("markt tierheim oeffnen @p");
            ctx.waitFor(mc -> mc.screen instanceof LadenScreen, 100);
            ctx.waitTicks(5);
            check("tierheim".equals(ctx.computeOnClient(mc -> WerkstattClientTest.field(mc.screen, "tab"))), "Fenster nicht auf dem Reiter Tierheim");
            for (String t : List.of("Katze · 20", "Hund · 30", "Papagei · 20", "Axolotl · 20", "Frosch · 15", "Hase · 15")) {
                check(WerkstattClientTest.button(ctx, t, true).equals("aktiv"), "Tier fehlt: " + t);
            }
            check(WerkstattClientTest.button(ctx, "Konto ·", true).equals("fehlt"), "Kaufen ohne Tier");

            // 2) Katze → schwarz → falscher Name: Knopf aus; gefälschte Aktion: abgelehnt
            WerkstattClientTest.press(ctx, "Katze · 20", true);
            ctx.waitTicks(2);
            check(WerkstattClientTest.button(ctx, "Britisch Kurzhaar", false).equals("aktiv"), "Fellarten fehlen");
            WerkstattClientTest.press(ctx, "schwarz", false);
            ctx.waitTicks(2);
            type(ctx, "Name", "Mieze!");
            ctx.waitTicks(2);
            check(WerkstattClientTest.button(ctx, "Konto · 20", true).equals("inaktiv"), "Kaufen mit falschem Namen möglich");
            long bal0 = balance(sp);
            Views.Action forged = Views.Action.of("pet_buy");
            forged.id = "katze";
            forged.text = "schwarz";
            forged.name = "Mieze§c!";
            WerkstattClientTest.action(ctx, forged);
            ctx.waitTicks(10);
            Views.View v = (Views.View) ctx.computeOnClient(mc -> WerkstattClientTest.field(mc.screen, "view"));
            check(v.error && balance(sp) == bal0 && pets(sp) == 0, "Gefälschter Name angenommen: " + v.message);
            ctx.waitTicks(25);   // Doppelklick-Schutz (1 s)

            // 3) Richtiger Name → „Konto“: Katze gezähmt neben dem Spieler
            type(ctx, "Name", "Mieze");
            ctx.waitTicks(2);
            check(WerkstattClientTest.button(ctx, "Konto · 20", true).equals("aktiv"), "Kaufen-Knopf aus");
            ctx.takeScreenshot("brandt-04-tierheim");
            check(preview(ctx, "katze/schwarz", "Cat"), "Vorschau zeigt keine Katze");
            WerkstattClientTest.press(ctx, "Konto · 20", true);
            ctx.waitTicks(10);
            check(balance(sp) == bal0 - 200, "Preis nicht abgezogen: " + bal0 + " → " + balance(sp));
            String cat = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                Tierheim.Halter h = MarktRuntime.data().tierheim.get(p.getUUID().toString());
                if (h == null || h.tiere.size() != 1) return "Liste: " + (h == null ? "fehlt" : h.tiere.size());
                Tierheim.Tier t = h.tiere.getFirst();
                Entity e = p.level().getEntity(UUID.fromString(t.entity));
                if (!(e instanceof Cat c)) return "keine Katze: " + e;
                if (c.distanceTo(p) > 4.5) return "zu weit weg: " + c.distanceTo(p);
                if (!c.isTame() || !c.isOwnedBy(p)) return "nicht gezähmt";
                if (!c.getVariant().is(CatVariants.ALL_BLACK)) return "Fell: " + c.getVariant();
                if (!"Mieze".equals(c.getCustomName() == null ? null : c.getCustomName().getString())) return "Name: " + c.getCustomName();
                if (!c.entityTags().contains(Tierheim.OWNER_TAG + p.getUUID())) return "Besitzer-Tag fehlt";
                return "ok";
            });
            check(cat.equals("ok"), "Katze: " + cat);
            check(chatHas("Hier ist Mieze"), "Erfolgsmeldung fehlt im Chat: " + chatText());
            Views.View after = (Views.View) ctx.computeOnClient(mc -> WerkstattClientTest.field(mc.screen, "view"));
            check(after.brandt.tierheim.pets == 1 && !after.brandt.tierheim.blocker.isEmpty(), "Fenster zeigt den neuen Stand nicht");
            check(WerkstattClientTest.button(ctx, "Hund · 30", true).equals("inaktiv"), "Tiere wählbar trotz Wochenlimit");
            ctx.takeScreenshot("brandt-05-tierheim-adoptiert");

            // 4) Wochenlimit: auch eine gefälschte Aktion wird abgelehnt
            ctx.waitTicks(25);
            Views.Action dog = Views.Action.of("pet_buy");
            dog.id = "hund";
            dog.text = "gefleckt";
            dog.name = "Bello";
            WerkstattClientTest.action(ctx, dog);
            ctx.waitTicks(10);
            Views.View w = (Views.View) ctx.computeOnClient(mc -> WerkstattClientTest.field(mc.screen, "view"));
            check(w.error && w.message.contains("Diese Woche") && balance(sp) == bal0 - 200 && pets(sp) == 1, "Wochenlimit: " + w.message);

            // 5) Neue Woche: Frosch an der Leine, aus dem Fenster
            newWeek(sp);
            sp.getServer().runCommand("markt tierheim oeffnen @p");
            ctx.waitTicks(25);
            WerkstattClientTest.press(ctx, "Frosch · 15", true);
            ctx.waitTicks(2);
            WerkstattClientTest.press(ctx, "grün, kalt", false);
            type(ctx, "Name", "Quaki");
            ctx.waitTicks(2);
            ctx.takeScreenshot("brandt-06-tierheim-frosch");
            check(preview(ctx, "frosch/kalt", "Frog"), "Vorschau zeigt keinen Frosch");
            WerkstattClientTest.press(ctx, "Konto · 15", true);
            ctx.waitTicks(10);
            String frog = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                Tierheim.Halter h = MarktRuntime.data().tierheim.get(p.getUUID().toString());
                if (h == null || h.tiere.size() != 2) return "Liste: " + (h == null ? "fehlt" : h.tiere.size());
                Entity e = p.level().getEntity(UUID.fromString(h.tiere.get(1).entity));
                if (!(e instanceof Frog f)) return "kein Frosch: " + e;
                if (!f.isLeashed() || f.getLeashHolder() != p) return "nicht an der Leine";
                if (!f.getVariant().is(FrogVariants.COLD)) return "Farbe";
                return "ok";
            });
            check(frog.equals("ok") && balance(sp) == bal0 - 350, "Frosch: " + frog + " · " + balance(sp));
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        }
        CHAT.clear();
    }

    /** Vorschau-Tier im Fenster (nur Client): für „art/variante“ ein Tier der erwarteten Klasse angelegt. */
    private static boolean preview(ClientGameTestContext ctx, String key, String cls) {
        return ctx.computeOnClient(mc -> {
            Object cache = WerkstattClientTest.field(WerkstattClientTest.field(mc.screen, "preview"), "cache");
            Object e = cache instanceof Map<?, ?> m ? m.get(key) : null;
            return e != null && e.getClass().getSimpleName().equals(cls);
        });
    }

    private static void type(ClientGameTestContext ctx, String hint, String text) {
        boolean ok = ctx.computeOnClient(mc -> mc.screen != null && typeIn(mc.screen.children(), hint, text));
        if (!ok) throw new AssertionError("Eingabefeld nicht gefunden: " + hint);
    }

    private static boolean typeIn(List<? extends GuiEventListener> children, String hint, String text) {
        for (var child : children) {
            if (child instanceof EditBox e && e.getMessage().getString().equals(hint)) {
                e.setValue(text);
                return true;
            }
            if (child instanceof ContainerEventHandler c && typeIn(c.children(), hint, text)) return true;
        }
        return false;
    }

    /** Wie das Tierheim im Chat aussah (Client vor 0.7.0). */
    private void chat(ClientGameTestContext ctx) {
        TestWorldSave save;
        UUID catId, frogId;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            save = sp.getWorldSave();
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule show_advancement_messages false");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Tierheim-Test");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Event-Schnellstart hat die Economy nicht aktiviert");
            check(!sp.getServer().computeOnServer(s -> AdminService.isAdmin(player(s))), "Testspieler darf kein Admin sein");
            String defaults = sp.getServer().computeOnServer(s -> {
                var c = MarktRuntime.config().tierheim;
                return c.enabled + "/" + c.onlyAtNpc + "/" + c.perWeek + "/" + c.maxPets + "/" + c.art(Tierheim.Art.KATZE).price + "/" + c.art(Tierheim.Art.HUND).price;
            });
            check(defaults.equals("true/true/1/3/20.0/30.0"), "Standardwerte des Tierheims: " + defaults);
            // freie Wiese um den Spieler
            BlockPos base = ctx.computeOnClient(mc -> mc.player.blockPosition());
            fill(sp, base.offset(-7, -1, -7), base.offset(7, -1, 7), "minecraft:grass_block");
            fill(sp, base.offset(-7, 0, -7), base.offset(7, 4, 7), "minecraft:air");
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 20");
            sp.getServer().runOnServer(s -> Economy.pay(player(s), Money.ofCoins(200), "test", "Startkapital"));
            ctx.waitTicks(20);
            sp.getClientLevel().waitForChunksRender();

            // 1) Nicht bei Brandt: abgelehnt, nichts vorgemerkt
            command(ctx, "tierheim aussehen katze schwarz");
            ctx.waitTicks(5);
            check(chatHas("Aussuchen kannst du nur bei mir"), "Keine Ablehnung abseits von Brandt: " + chatText());
            check(sp.getServer().computeOnServer(s -> TierheimService.offer(player(s).getUUID()) == null), "Abseits von Brandt vorgemerkt");

            // 2) Storyteller-NPC öffnet das Tierheim (Konsole)
            CHAT.clear();
            sp.getServer().runCommand("markt tierheim oeffnen @p");
            ctx.waitTicks(5);
            check(chatHas("Brandts Tierheim") && chatHas("Deine Haustiere: 0/3") && chatHas("noch 1 Adoption frei"), "Übersicht: " + chatText());
            check(ctx.computeOnClient(mc -> mc.screen == null), "Alter Client: Fenster statt Chat-Menü");
            String katze = click("Katze – ");
            check("/tierheim art katze".equals(katze), "Knopf „Katze“: " + katze + " · " + chatText());
            check(click("Hund – ") != null && click("Papagei – ") != null && click("Axolotl – ") != null && click("Frosch – ") != null
                    && click("Hase – ") != null, "Nicht alle Tiere im Menü: " + chatText());
            showChat(ctx, "tierheim-01-menue");

            // 3) Katze → Fell „schwarz“
            CHAT.clear();
            clickCommand(ctx, katze);
            ctx.waitTicks(5);
            check(chatHas("welches Fell soll sie haben?"), "Fellwahl: " + chatText());
            String schwarz = click("schwarz]");
            check("/tierheim aussehen katze schwarz".equals(schwarz), "Knopf „schwarz“: " + schwarz);
            check(click("Siam") != null && click("Britisch Kurzhaar") != null, "Fellarten fehlen: " + chatText());
            CHAT.clear();
            clickCommand(ctx, schwarz);
            ctx.waitTicks(5);
            check(chatHas("Eine Katze, schwarz. Wie soll sie heißen?"), "Namensfrage: " + chatText());
            String prefix = suggestion("Namen eingeben");
            check(prefix != null && prefix.startsWith("/tierheim name ") && prefix.endsWith(" "), "Knopf „Namen eingeben“: " + prefix);
            showChat(ctx, "tierheim-02-aussehen");

            // 4) Falsche Namen: abgelehnt, der Schritt bleibt offen
            CHAT.clear();
            // (§ würfe der Server als unerlaubtes Zeichen schon beim Empfang raus – das prüft TierheimTest)
            command(ctx, prefix.substring(1) + "Mieze!");
            ctx.waitTicks(5);
            check(chatHas("nur Buchstaben, Ziffern"), "Sonderzeichen im Namen: " + chatText());
            command(ctx, prefix.substring(1) + "x".repeat(25));
            ctx.waitTicks(5);
            check(chatHas("zu lang"), "Zu langer Name: " + chatText());
            command(ctx, prefix.substring(1).strip());
            ctx.waitTicks(5);
            check(chatHas("nicht leer"), "Leerer Name: " + chatText());

            // 5) Name „Mieze“ → Preis und Knöpfe
            CHAT.clear();
            command(ctx, prefix.substring(1) + "Mieze");
            ctx.waitTicks(5);
            check(chatHas("Eine Katze, schwarz, namens „Mieze“ – "), "Bestätigung: " + chatText());
            String konto = click("Konto");
            check(konto != null && konto.startsWith("/tierheim kaufen ") && konto.endsWith(" konto"), "Knopf „Konto“: " + konto);
            check(suggestion("Anderer Name") != null && click("Abbrechen") != null, "Knöpfe fehlen: " + chatText());
            check(!prefix.contains(konto.split(" ")[2]), "Kaufen nutzt denselben Schlüssel wie die Namenseingabe");
            showChat(ctx, "tierheim-03-bestaetigen");

            // 6) Klick „Konto“: −20, Katze neben dem Spieler
            long bal0 = balance(sp);
            CHAT.clear();
            clickCommand(ctx, konto);
            ctx.waitTicks(10);
            check(balance(sp) == bal0 - 200, "Preis nicht abgezogen: " + bal0 + " → " + balance(sp));
            check(chatHas("Hier ist Mieze"), "Erfolgsmeldung: " + chatText());
            String cat = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                Tierheim.Halter h = MarktRuntime.data().tierheim.get(p.getUUID().toString());
                if (h == null || h.tiere.size() != 1) return "Liste: " + (h == null ? "fehlt" : h.tiere.size());
                Tierheim.Tier t = h.tiere.getFirst();
                Entity e = p.level().getEntity(UUID.fromString(t.entity));
                if (!(e instanceof Cat c)) return "keine Katze: " + e;
                if (c.distanceTo(p) > 4.5) return "zu weit weg: " + c.distanceTo(p);
                if (!c.isTame() || !c.isOwnedBy(p)) return "nicht gezähmt/Besitzer: " + c.isTame();
                if (!c.getVariant().is(CatVariants.ALL_BLACK)) return "Fell: " + c.getVariant();
                if (!"Mieze".equals(c.getCustomName() == null ? null : c.getCustomName().getString())) return "Name: " + c.getCustomName();
                if (!c.isPersistenceRequired() || c.isBaby() || c.isOrderedToSit()) return "persistent/Jungtier/sitzt";
                if (!c.entityTags().contains(Tierheim.OWNER_TAG + p.getUUID()) || !c.entityTags().contains(Tierheim.PET_TAG + t.id)) return "Tags: " + c.entityTags();
                if (!c.onGround()) return "nicht auf festem Boden";
                if (!"katze/schwarz/Mieze/200".equals(t.art + "/" + t.variante + "/" + t.name + "/" + t.price)) return "Eintrag: " + t.art + "/" + t.variante + "/" + t.name;
                return "ok:" + c.getUUID();
            });
            check(cat.startsWith("ok:"), "Katze: " + cat);
            catId = UUID.fromString(cat.substring(3));
            check(ctx.computeOnClient(mc -> mc.screen == null), "Klick hat eine Rückfrage geöffnet");
            // derselbe Knopf noch einmal: gilt nicht
            CHAT.clear();
            clickCommand(ctx, konto);
            ctx.waitTicks(5);
            check(balance(sp) == bal0 - 200 && pets(sp) == 1, "Zweiter Klick auf denselben Knopf hat gekauft");
            check(chatHas("gilt nicht"), "Kein Hinweis beim zweiten Klick: " + chatText());
            // Bild: Katze neben dem Spieler
            UUID cid = catId;
            look(ctx, sp, cid);
            ctx.runOnClient(mc -> mc.options.hideGui = true);
            ctx.waitTicks(10);
            ctx.takeScreenshot("tierheim-04-katze");
            // von hinten: Spieler und Katze nebeneinander (Blick etwas an der Katze vorbei)
            float[] rot = ctx.computeOnClient(mc -> new float[]{mc.player.getYRot(), mc.player.getXRot()});
            ctx.getInput().lookAt(rot[0] + 35f, 25f);
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.waitTicks(10);
            ctx.takeScreenshot("tierheim-04b-katze-neben-spieler");
            ctx.runOnClient(mc -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });

            // 7) Zweite Adoption in derselben Woche: abgelehnt, nichts abgebucht
            CHAT.clear();
            sp.getServer().runCommand("markt tierheim oeffnen @p");
            ctx.waitTicks(5);
            check(chatHas("Deine Haustiere: 1/3 · Mieze (Katze, schwarz)") && chatHas("schon adoptiert – nächste Adoption ab Montag"), "Übersicht nach dem Kauf: " + chatText());
            CHAT.clear();
            command(ctx, "tierheim aussehen hund gefleckt");
            ctx.waitTicks(5);
            check(chatHas("Diese Woche hast du schon ein Tier mitgenommen"), "Wochenlimit: " + chatText());
            check(balance(sp) == bal0 - 200 && sp.getServer().computeOnServer(s -> TierheimService.offer(player(s).getUUID()) == null), "Trotz Wochenlimit vorgemerkt");

            // 8) Wochenwechsel (simuliert) – eingemauert: kein Platz, nichts abgebucht
            newWeek(sp);
            String frogBuy = adopt(ctx, "frosch", "kalt", "Quaki");
            long bal1 = balance(sp);
            // Katze vorher zur Seite setzen (sonst steckte sie gleich in der Mauer)
            BlockPos aside = base.offset(6, 0, 6);
            sp.getServer().runOnServer(s -> {
                Cat c = (Cat) s.overworld().getEntity(cid);
                c.setOrderedToSit(true);
                c.setInSittingPose(true);
                c.snapTo(aside.getBottomCenter());
            });
            fill(sp, base.offset(-4, 0, -4), base.offset(4, 3, 4), "minecraft:stone");
            fill(sp, base, base.offset(0, 1, 0), "minecraft:air");
            CHAT.clear();
            clickCommand(ctx, frogBuy);
            ctx.waitTicks(5);
            check(chatHas("kein Platz") && balance(sp) == bal1 && pets(sp) == 1, "Eingemauert: " + balance(sp) + " · " + chatText());
            fill(sp, base.offset(-4, 0, -4), base.offset(4, 3, 4), "minecraft:air");
            ctx.waitTicks(5);
            // jetzt mit Platz: Frosch an der Leine
            frogBuy = adopt(ctx, "frosch", "kalt", "Quaki");
            CHAT.clear();
            clickCommand(ctx, frogBuy);
            ctx.waitTicks(10);
            check(balance(sp) == bal1 - 150, "Frosch: " + bal1 + " → " + balance(sp));
            check(chatHas("an die Leine gelegt"), "Leinen-Meldung: " + chatText());
            String frog = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                Tierheim.Tier t = MarktRuntime.data().tierheim.get(p.getUUID().toString()).tiere.get(1);
                Entity e = p.level().getEntity(UUID.fromString(t.entity));
                if (!(e instanceof Frog f)) return "kein Frosch: " + e;
                if (!f.isLeashed() || f.getLeashHolder() != p) return "nicht an der Leine des Spielers: " + f.getLeashHolder();
                if (!f.getVariant().is(FrogVariants.COLD)) return "Farbe: " + f.getVariant();
                if (!f.entityTags().contains(Tierheim.OWNER_TAG + p.getUUID())) return "Besitzer-Tag fehlt: " + f.entityTags();
                if (!f.isPersistenceRequired() || !"Quaki".equals(f.getCustomName().getString())) return "persistent/Name";
                return "ok:" + f.getUUID();
            });
            check(frog.startsWith("ok:"), "Frosch: " + frog);
            frogId = UUID.fromString(frog.substring(3));

            // 9) Schutz: Fremder kann nicht verletzen, anleinen oder benutzen; der Besitzer schon
            UUID fid = frogId;
            String guard = sp.getServer().computeOnServer(s -> {
                ServerLevel lvl = s.overworld();
                ServerPlayer owner = player(s);
                FakePlayer stranger = FakePlayer.get(lvl, new GameProfile(UUID.nameUUIDFromBytes("fremder".getBytes()), "Fremder"));
                if (AdminService.isAdmin(stranger)) return "Fremder ist Admin";
                Frog f = (Frog) lvl.getEntity(fid);
                Cat c = (Cat) lvl.getEntity(cid);
                stranger.setPos(f.getX() + 1, f.getY(), f.getZ());
                stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
                float hf = f.getHealth(), hc = c.getHealth();
                boolean hurt = f.hurtServer(lvl, lvl.damageSources().playerAttack(stranger), 2) | c.hurtServer(lvl, lvl.damageSources().playerAttack(stranger), 2);
                if (hurt || f.getHealth() != hf || c.getHealth() != hc) return "Fremder hat verletzt";
                InteractionResult use = UseEntityCallback.EVENT.invoker().interact(stranger, lvl, InteractionHand.MAIN_HAND, f, null);
                InteractionResult att = AttackEntityCallback.EVENT.invoker().interact(stranger, lvl, InteractionHand.MAIN_HAND, c, null);
                if (use != InteractionResult.FAIL || att != InteractionResult.FAIL) return "Fremder darf anfassen: " + use + "/" + att;
                if (f.getLeashHolder() != owner) return "Leine gewechselt";
                if (UseEntityCallback.EVENT.invoker().interact(owner, lvl, InteractionHand.MAIN_HAND, f, null) != InteractionResult.PASS) return "Besitzer darf nicht";
                if (!TierheimTiere.mayTouch(owner, c) || TierheimTiere.mayTouch(stranger, c)) return "mayTouch";
                if (!owner.getUUID().equals(TierheimTiere.owner(c)) || !owner.getUUID().equals(TierheimTiere.owner(f))) return "Besitzer erkannt falsch";
                boolean own = f.hurtServer(lvl, lvl.damageSources().playerAttack(owner), 1);
                if (!own || f.getHealth() >= hf) return "Besitzer kann nicht verletzen";
                f.setHealth(f.getMaxHealth());
                return "ok";
            });
            check(guard.equals("ok"), "Schutz: " + guard);

            // 10) Wochenwechsel: Axolotl im Eimer
            newWeek(sp);
            String axBuy = adopt(ctx, "axolotl", "tuerkis", "Blubb");
            long bal2 = balance(sp);
            CHAT.clear();
            clickCommand(ctx, axBuy);
            ctx.waitTicks(10);
            check(balance(sp) == bal2 - 200 && pets(sp) == 3, "Axolotl: " + balance(sp) + ", " + pets(sp) + " Haustiere");
            check(chatHas("schwimmt im Eimer"), "Eimer-Meldung: " + chatText());
            String bucket = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                for (ItemStack st : p.getInventory().getNonEquipmentItems()) {
                    if (!st.is(Items.AXOLOTL_BUCKET)) continue;
                    if (!"Blubb".equals(st.getHoverName().getString())) return "Name: " + st.getHoverName().getString();
                    if (st.get(DataComponents.AXOLOTL_VARIANT) != Axolotl.Variant.CYAN) return "Farbe: " + st.get(DataComponents.AXOLOTL_VARIANT);
                    CustomData d = st.get(DataComponents.BUCKET_ENTITY_DATA);
                    if (d == null || !d.copyTag().getCompoundOrEmpty(Tierheim.BUCKET_KEY).getStringOr("owner", "").equals(p.getUUID().toString())) return "Eimer-Daten: " + d;
                    return "ok";
                }
                return "kein Eimer";
            });
            check(bucket.equals("ok"), "Axolotl-Eimer: " + bucket);

            // 11) Viertes Tier bei drei lebenden: abgelehnt
            newWeek(sp);
            long bal3 = balance(sp);
            CHAT.clear();
            command(ctx, "tierheim art papagei");
            ctx.waitTicks(5);
            check(chatHas("Du hast schon 3 Haustiere") && balance(sp) == bal3, "Viertes Tier: " + chatText());

            // 12) Axolotl auskippen (wie mit dem Eimer) und wieder einfangen: Besitzer und Kennung bleiben
            BlockPos water = base.offset(3, 0, 3);
            String pour = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                ServerLevel lvl = s.overworld();
                ItemStack st = ItemStack.EMPTY;
                for (ItemStack x : p.getInventory().getNonEquipmentItems()) if (x.is(Items.AXOLOTL_BUCKET)) st = x;
                ((MobBucketItem) st.getItem()).checkExtraContent(p, lvl, st, water);
                List<Axolotl> found = lvl.getEntitiesOfClass(Axolotl.class, new AABB(water).inflate(2));
                if (found.size() != 1) return "Axolotl nach dem Auskippen: " + found.size();
                Axolotl a = found.getFirst();
                Tierheim.Tier t = MarktRuntime.data().tierheim.get(p.getUUID().toString()).tiere.get(2);
                if (!a.entityTags().contains(Tierheim.OWNER_TAG + p.getUUID()) || !a.entityTags().contains(Tierheim.PET_TAG + t.id)) return "Tags: " + a.entityTags();
                if (a.getVariant() != Axolotl.Variant.CYAN || !"Blubb".equals(a.getCustomName().getString())) return "Aussehen/Name";
                if (!a.getUUID().toString().equals(t.entity)) return "Eintrag nicht aktualisiert: " + t.entity;
                ItemStack again = new ItemStack(Items.AXOLOTL_BUCKET);
                a.saveToBucketTag(again);
                String owner = again.get(DataComponents.BUCKET_ENTITY_DATA).copyTag().getCompoundOrEmpty(Tierheim.BUCKET_KEY).getStringOr("id", "");
                if (!owner.equals(t.id)) return "Wieder eingefangen: Kennung " + owner;
                return "ok";
            });
            check(pour.equals("ok"), "Axolotl: " + pour);
            sp.getServer().runCommand("markt tierheim admin liste");
            String liste = sp.getServer().computeOnServer(s -> TierheimAdmin.adminList(null).stream().map(Component::getString).toList().toString());
            check(liste.contains("Brandts Tierheim: 3 Haustiere") && liste.contains("Blubb – "), "Admin-Liste: " + liste);
            command(ctx, "tierheim");
            ctx.waitTicks(5);
            showChat(ctx, "tierheim-05-drei");
        }

        // 13) Welt neu öffnen (wie ein Serverneustart): Tiere und Liste sind noch da
        try (TestSingleplayerContext sp = save.open()) {
            sp.getClientLevel().waitForChunksRender();
            ctx.waitTicks(40);
            UUID cid = catId, fid = frogId;
            String kept = sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                Tierheim.Halter h = MarktRuntime.data().tierheim.get(p.getUUID().toString());
                if (h == null || h.tiere.size() != 3) return "Liste: " + (h == null ? "fehlt" : h.tiere.size());
                Entity c = s.overworld().getEntity(cid);
                Entity f = s.overworld().getEntity(fid);
                if (!(c instanceof Cat cat) || !cat.isOwnedBy(p) || !"Mieze".equals(cat.getCustomName().getString())) return "Katze: " + c;
                if (!(f instanceof Frog frog) || !frog.entityTags().contains(Tierheim.OWNER_TAG + p.getUUID())) return "Frosch: " + f;
                return "ok";
            });
            check(kept.equals("ok"), "Nach dem Neu-Öffnen: " + kept);

            // 14) Der Frosch stirbt: aus der Liste gestrichen, wieder Platz
            CHAT.clear();
            sp.getServer().runOnServer(s -> ((Frog) s.overworld().getEntity(fid)).kill(s.overworld()));
            ctx.waitTicks(5);
            check(pets(sp) == 2, "Nach dem Tod: " + pets(sp));
            check(chatHas("Quaki ist gestorben"), "Todesmeldung: " + chatText());
            CHAT.clear();
            sp.getServer().runOnServer(s -> TierheimTexte.menu(player(s), false));
            ctx.waitTicks(5);
            check(chatHas("Deine Haustiere: 2/") && !chatHas("Quaki"), "Übersicht nach dem Tod: " + chatText());
            sp.getServer().runCommand("markt tierheim oeffnen @p");
            CHAT.clear();
            command(ctx, "tierheim art papagei");
            ctx.waitTicks(5);
            check(chatHas("welches Gefieder soll er haben?"), "Nach dem Tod wieder Platz: " + chatText());

            // 15) Admin: Woche zurücksetzen, Tier streichen
            String name = sp.getServer().computeOnServer(s -> player(s).getGameProfile().name());
            sp.getServer().runCommand("markt tierheim admin entfernen " + name + " Blubb");
            ctx.waitTicks(2);
            check(pets(sp) == 1, "Admin „entfernen“: " + pets(sp));
            sp.getServer().runOnServer(s -> MarktRuntime.data().tierheim.get(player(s).getUUID().toString()).week = TierheimService.week());
            sp.getServer().runCommand("markt tierheim admin zuruecksetzen " + name);
            ctx.waitTicks(2);
            check(sp.getServer().computeOnServer(s -> MarktRuntime.data().tierheim.get(player(s).getUUID().toString()).adoptedIn(TierheimService.week())) == 0,
                    "Admin „zuruecksetzen“");
        }
    }

    // ------------------------------------------------------------------ Hilfen

    /** Bis zur Kaufbestätigung durchklicken: Art, Aussehen, Name (getippt). @return Befehl hinter „[Konto]“ */
    private static String adopt(ClientGameTestContext ctx, String art, String variante, String name) {
        CHAT.clear();
        command(ctx, "tierheim art " + art);
        ctx.waitTicks(5);
        String look = click(Tierheim.Art.of(art).variante(variante).label() + "]");
        check(("/tierheim aussehen " + art + " " + variante).equals(look), "Aussehen-Knopf " + art + "/" + variante + ": " + look + " · " + chatText());
        clickCommand(ctx, look);
        ctx.waitTicks(5);
        String prefix = suggestion("Namen eingeben");
        check(prefix != null, "Namen eingeben: " + chatText());
        command(ctx, prefix.substring(1) + name);
        ctx.waitTicks(5);
        String konto = click("Konto");
        check(konto != null, "Konto-Knopf: " + chatText());
        return konto;
    }

    private static void newWeek(TestSingleplayerContext sp) {
        sp.getServer().runOnServer(s -> MarktRuntime.data().tierheim.get(player(s).getUUID().toString()).week = "2020-01-06");
    }

    private static void fill(TestSingleplayerContext sp, BlockPos a, BlockPos b, String block) {
        sp.getServer().runCommand("fill " + a.getX() + " " + a.getY() + " " + a.getZ() + " " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + block);
    }

    /** Kamera auf das Tier richten. */
    private static void look(ClientGameTestContext ctx, TestSingleplayerContext sp, UUID id) {
        double[] at = sp.getServer().computeOnServer(s -> {
            Entity e = s.overworld().getEntity(id);
            return new double[]{e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ()};
        });
        float[] rot = ctx.computeOnClient(mc -> {
            var eye = mc.player.getEyePosition();
            double dx = at[0] - eye.x, dy = at[1] - eye.y, dz = at[2] - eye.z;
            return new float[]{(float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)))};
        });
        ctx.getInput().lookAt(rot[0], rot[1]);
        ctx.waitTicks(5);
    }

    /** Chat-Befehl, wie getippt. */
    private static void command(ClientGameTestContext ctx, String cmd) {
        ctx.runOnClient(mc -> mc.player.connection.sendCommand(cmd));
    }

    /** Klick auf einen Text im Chat: Der Client schickt den Befehl auf demselben Weg wie beim Mausklick. */
    private static void clickCommand(ClientGameTestContext ctx, String cmd) {
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        ctx.runOnClient(mc -> mc.player.connection.sendUnattendedCommand(c, null));
    }

    /** Befehl hinter dem zuletzt empfangenen klickbaren Text, der mit „[label“ beginnt. */
    private static String click(String label) {
        for (int i = CHAT.size() - 1; i >= 0; i--) {
            String c = find(CHAT.get(i), label, false);
            if (c != null) return c;
        }
        return null;
    }

    /** Vorgefüllte Chatzeile hinter „[label…]“ (ClickEvent.SuggestCommand). */
    private static String suggestion(String label) {
        for (int i = CHAT.size() - 1; i >= 0; i--) {
            String c = find(CHAT.get(i), label, true);
            if (c != null) return c;
        }
        return null;
    }

    private static String find(Component c, String label, boolean suggest) {
        if (c.getString().startsWith("[" + label) || (label.endsWith("]") && c.getString().equals("[" + label))) {
            if (!suggest && c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand rc) return rc.command();
            if (suggest && c.getStyle().getClickEvent() instanceof ClickEvent.SuggestCommand sc) return sc.command();
        }
        for (Component s : c.getSiblings()) {
            String r = find(s, label, suggest);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean chatHas(String text) {
        for (Component c : CHAT) if (c.getString().contains(text)) return true;
        return false;
    }

    private static String chatText() {
        StringBuilder b = new StringBuilder();
        for (Component c : CHAT) b.append(" | ").append(c.getString());
        return b.toString();
    }

    private static void showChat(ClientGameTestContext ctx, String shot) {
        ctx.setScreen(() -> new ChatScreen("", false));
        ctx.waitTicks(5);
        ctx.takeScreenshot(shot);
        ctx.setScreen(() -> null);
        ctx.waitTicks(2);
    }

    private static long balance(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> Economy.balance(player(s)));
    }

    private static int pets(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> {
            Tierheim.Halter h = MarktRuntime.data().tierheim.get(player(s).getUUID().toString());
            return h == null ? 0 : h.tiere.size();
        });
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
}
