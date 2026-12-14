package de.twogg.markt.test;

import com.google.gson.JsonElement;
import de.twogg.economy.api.Economy;
import de.twogg.economy.core.Money;
import de.twogg.markt.TestHooks;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.api.MarktWerkstatt;
import de.twogg.markt.client.LadenScreen;
import de.twogg.markt.compat.FarmweltCompat;
import de.twogg.markt.core.Werkstatt;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Payloads;
import de.twogg.markt.net.Views;
import de.twogg.markt.server.BrandtService;
import de.twogg.markt.server.Sessions;
import de.twogg.markt.server.WerkstattAdmin;
import de.twogg.markt.server.WerkstattService;
import de.twogg.markt.server.WerkstattTexte;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Teil 1 (seit 0.7.0): Brandts Fenster, Reiter „Werkstatt“ und „Farmwelt-Zeit“ (siehe {@link #window}).
 * <p>
 * Teil 2 – alter Client ohne Reiter ({@code TestHooks.forceChat}): Brandts Werkstatt (seit 0.6.1.s1) wie ein normaler Spieler (ohne Adminrechte), nur über Chat und klickbare Texte:
 * abseits von Brandt abgelehnt → NPC öffnet ({@code markt werkstatt oeffnen @p}) → Preis nennen → Klick „Abgeben“ zieht die
 * Gebühr ab → Werkstattmarke über die Schnittstelle (gleicher Schlüssel zählt nicht doppelt), Klick „Ja“ macht den
 * zweiten Auftrag gratis → dritter Auftrag, der vierte scheitert am Limit → zu früh abholen geht nicht → Welt neu
 * öffnen (Neustart) mit offenen Aufträgen → Wartezeit verkürzt: Fertigmeldung im Chat → volles Inventar: alles bleibt
 * liegen → Abholen mit gleichen Verzauberungen, Namen, Beschreibung, Amboss-Kosten und voller Haltbarkeit → Admin gibt
 * den letzten Auftrag unrepariert zurück und erstattet die Gebühr (Screenshots {@code werkstatt-*}).
 */
public final class WerkstattClientTest implements FabricClientGameTest {
    private static final List<Component> CHAT = new CopyOnWriteArrayList<>();
    /** Die Spitzhacke, wie sie abgegeben wurde. */
    private static JsonElement original;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // Seit 0.7.0.s1: Mindestabstand zwischen Aktionen aus – Tests schicken mehrere Aktionen im selben Tick
        TestHooks.reset();
        TestHooks.noActionGap = true;
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) CHAT.add(msg);
        });
        // Teil 1 (seit 0.7.0): Brandts Fenster mit den Reitern „Werkstatt“ und „Farmwelt-Zeit“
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
     * Brandts Fenster: {@code markt werkstatt oeffnen @p} öffnet den Reiter „Werkstatt“ mit allen beschädigten Teilen im
     * Inventar (nicht nur der Hand) und ihren Preisen → Spitzhacke aus Platz 5 per „Konto“ → Schwert mit nur einem Fluch gilt
     * nicht als verzaubert, per Werkstattmarke → Teil zwischen Ansicht und Klick verändert: abgelehnt, nichts abgebucht →
     * Limit 3 auch bei einer gefälschten Aktion → fertig: „Abholen“ → Reiter „Farmwelt-Zeit“ ohne Farmwelt: „nicht verfügbar“.
     */
    private void window(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule show_advancement_messages false");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Werkstatt-Fenster");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Event-Schnellstart hat die Economy nicht aktiviert");
            check(sp.getServer().computeOnServer(s -> BrandtService.hasWindow(player(s))), "Client 0.7.0 wird nicht als Fenster-Client erkannt");
            sp.getServer().runOnServer(s -> {
                ServerPlayer p = player(s);
                Economy.pay(p, Money.ofCoins(100), "test", "Startkapital");
                var ench = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                var inv = p.getInventory();
                inv.clearContent();
                ItemStack boots = named(new ItemStack(Items.LEATHER_BOOTS), "Alte Stiefel");
                boots.setDamageValue(20);
                inv.setItem(3, boots);
                ItemStack pick = named(new ItemStack(Items.DIAMOND_PICKAXE), "Brandts Prüfstück");
                pick.enchant(ench.getOrThrow(Enchantments.EFFICIENCY), 2);
                pick.setDamageValue((int) Math.round(1561 * 0.65));
                inv.setItem(5, pick);
                ItemStack sword = named(new ItemStack(Items.IRON_SWORD), "Fluchschwert");
                sword.enchant(ench.getOrThrow(Enchantments.VANISHING_CURSE), 1);
                sword.setDamageValue(125);
                inv.setItem(7, sword);
                inv.setItem(8, named(new ItemStack(Items.IRON_AXE), "Neue Axt"));   // heil: nicht in der Liste
                inv.setSelectedSlot(0);
            });
            ctx.waitTicks(5);

            // 1) NPC öffnet die Werkstatt: Brandts Fenster, Reiter „Werkstatt“
            sp.getServer().runCommand("markt werkstatt oeffnen @p");
            ctx.waitFor(mc -> mc.screen instanceof LadenScreen, 100);
            ctx.waitTicks(5);
            check("werkstatt".equals(ctx.computeOnClient(mc -> field(mc.screen, "tab"))), "Fenster nicht auf dem Reiter Werkstatt: " + ctx.computeOnClient(mc -> field(mc.screen, "tab")));
            check(button(ctx, "Kaufen", false).equals("aktiv") && button(ctx, "Verkaufen", false).equals("aktiv") && button(ctx, "Werkstatt", false).equals("aktiv")
                    && button(ctx, "Farmwelt-Zeit", false).equals("aktiv") && button(ctx, "Tierheim", false).equals("aktiv"), "Reiter fehlen");
            check(button(ctx, "Alte Stiefel", false).equals("aktiv") && button(ctx, "Brandts Prüfstück", false).equals("aktiv")
                    && button(ctx, "Fluchschwert", false).equals("aktiv"), "Beschädigte Teile fehlen in der Liste: " + labels(ctx) + " · "
                    + Views.GSON.toJson(((Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"))).brandt));
            check(button(ctx, "Neue Axt", false).equals("fehlt"), "Unbeschädigte Axt in der Liste");
            check(button(ctx, "Werkstattmarke", true).equals("fehlt"), "Marken-Knopf ohne Marke");

            // 2) Spitzhacke wählen: 65 % abgenutzt, verzaubert → 4,1; vom Konto
            press(ctx, "Brandts Prüfstück", false);
            ctx.waitTicks(2);
            check(button(ctx, "Konto · 4,1", true).equals("aktiv"), "Preis der Spitzhacke (4,1 erwartet)");
            ctx.takeScreenshot("brandt-01-werkstatt");
            long bal0 = balance(sp);
            press(ctx, "Konto · 4,1", true);
            ctx.waitTicks(10);
            check(balance(sp) == bal0 - 41, "Gebühr nicht abgezogen: " + bal0 + " → " + balance(sp));
            check(orders(sp) == 1 && sp.getServer().computeOnServer(s -> player(s).getInventory().getItem(5).isEmpty()), "Spitzhacke nicht abgegeben");
            check(chatHas("Abgemacht."), "Erfolgsmeldung fehlt im Chat: " + chatText());
            check(!((Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"))).error, "Fenster meldet einen Fehler");

            // 3) Schwert mit nur einem Fluch: nicht „verzaubert“ (1 × 1,5 = 1,5), mit Werkstattmarke
            sp.getServer().runOnServer(s -> MarktWerkstatt.giveToken(player(s).getUUID(), "Spieler", "icebreaker:fenster-1"));
            sp.getServer().runCommand("markt werkstatt oeffnen @p");
            ctx.waitTicks(5);
            press(ctx, "Fluchschwert", false);
            ctx.waitTicks(2);
            check(button(ctx, "Konto · 1,5", true).equals("aktiv"), "Fluch zählt als Verzauberung");
            press(ctx, "Werkstattmarke (1)", false);
            ctx.waitTicks(10);
            String sword = sp.getServer().computeOnServer(s -> kunde(s).auftraege.size() + "/" + kunde(s).marken + "/" + kunde(s).auftraege.get(1).marke);
            check(sword.equals("2/0/true") && balance(sp) == bal0 - 41, "Schwert mit Marke: " + sword + " · " + balance(sp));

            // 4) Stiefel zwischen Ansicht und Klick verändert: abgelehnt, nichts abgebucht
            press(ctx, "Alte Stiefel", false);
            ctx.waitTicks(2);
            sp.getServer().runOnServer(s -> player(s).getInventory().getItem(3).setDamageValue(30));
            press(ctx, "Konto ·", true);
            ctx.waitTicks(10);
            Views.View v = (Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"));
            check(v.error && v.message.contains("verändert"), "Veränderter Stiefel nicht abgelehnt: " + v.message);
            check(orders(sp) == 2 && balance(sp) == bal0 - 41, "Veränderter Stiefel abgebucht");
            // neuer Preis steht jetzt im Fenster – jetzt klappt es
            press(ctx, "Konto ·", true);
            ctx.waitTicks(10);
            long fee3 = sp.getServer().computeOnServer(s -> MarktRuntime.config().werkstatt.fee("minecraft:leather_boots", 30, 65, false));
            check(orders(sp) == 3 && balance(sp) == bal0 - 41 - fee3, "Stiefel: " + orders(sp) + " · " + balance(sp));

            // 5) Limit: auch eine selbst gebaute Aktion wird abgelehnt
            sp.getServer().runOnServer(s -> {
                ItemStack helm = new ItemStack(Items.GOLDEN_HELMET);
                helm.setDamageValue(10);
                player(s).getInventory().setItem(10, helm);
            });
            String helmCode = sp.getServer().computeOnServer(s -> Integer.toHexString(Stacks.toString(s.registryAccess(), player(s).getInventory().getItem(10)).hashCode() & 0x7fffffff));
            Views.Action forged = Views.Action.of("repair");
            forged.count = 10;
            forged.text = helmCode;
            forged.name = "konto";
            action(ctx, forged);
            ctx.waitTicks(10);
            check(orders(sp) == 3 && sp.getServer().computeOnServer(s -> player(s).getInventory().getItem(10).is(Items.GOLDEN_HELMET)), "Vierter Auftrag angenommen");

            // 6) Fertig: „Abholen“ im Fenster
            sp.getServer().runOnServer(s -> {
                long now = MarktRuntime.now();
                kunde(s).auftraege.get(0).readyAt = now - 1;
                kunde(s).auftraege.get(1).readyAt = now - 1;
            });
            sp.getServer().runCommand("markt werkstatt oeffnen @p");
            ctx.waitTicks(10);
            check(button(ctx, "Abholen", false).equals("aktiv"), "Kein Knopf „Abholen“");
            ctx.takeScreenshot("brandt-02-werkstatt-abholen");
            press(ctx, "Abholen", false);
            ctx.waitTicks(10);
            String back = sp.getServer().computeOnServer(s -> {
                var inv = player(s).getInventory();
                int pick = -1, sw = -1;
                for (ItemStack st : inv.getNonEquipmentItems()) {
                    if (st.is(Items.DIAMOND_PICKAXE)) pick = st.getDamageValue();
                    if (st.is(Items.IRON_SWORD)) sw = st.getDamageValue();
                }
                return pick + "/" + sw + "/" + kunde(s).auftraege.size();
            });
            check(back.equals("0/0/1"), "Abholen: " + back);

            // 7) Reiter „Farmwelt-Zeit“: ohne TwoGG Farmwelt „nicht verfügbar“, Kaufen geht nicht
            sp.getServer().runCommand("markt zeit oeffnen @p");
            ctx.waitTicks(10);
            check("zeit".equals(ctx.computeOnClient(mc -> field(mc.screen, "tab"))), "Fenster nicht auf dem Reiter Farmwelt-Zeit");
            Views.View z = (Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"));
            check(z.brandt != null && z.brandt.zeit != null && !z.brandt.zeit.available, "Farmwelt-Zeit verfügbar ohne Farmwelt");
            check(button(ctx, "Kaufen ·", true).equals("fehlt"), "Kaufen-Knopf ohne Farmwelt");
            ctx.takeScreenshot("brandt-03-zeit");
            action(ctx, Views.Action.of("zeit_buy"));
            ctx.waitTicks(10);
            Views.View z2 = (Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"));
            check(z2.error && z2.message.contains("Farmwelt nicht verfügbar"), "Zeitkauf ohne Farmwelt: " + z2.message);

            // 7b) Mit Farmwelt (Antworten wie de.twogg.farmwelt.TimeShop, hier nachgestellt): Angebot, Kaufen
            AtomicInteger bought = new AtomicInteger();
            TestHooks.farmweltStatus = p -> "{\"enabled\":true,\"minutes\":60,\"price\":25.0,\"priceText\":\"25 WLC\",\"canBuy\":" + (bought.get() == 0)
                    + ",\"reason\":" + (bought.get() == 0 ? "null" : "\"Diese Woche schon gekauft.\"") + ",\"remainingSeconds\":" + (1800 + bought.get() * 3600)
                    + ",\"dayEndsInSeconds\":14400,\"warning\":\"Die Zusatzzeit gilt nur heute bis 05:00 Uhr.\"}";
            TestHooks.farmweltBuy = p -> {
                bought.incrementAndGet();
                return "{\"ok\":true,\"message\":\"+60 Min Farmwelt-Zeit gekauft.\",\"remainingSeconds\":5400}";
            };
            try {
                sp.getServer().runCommand("markt zeit oeffnen @p");
                ctx.waitTicks(10);
                Views.View z3 = (Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"));
                check(z3.brandt.zeit.available && z3.brandt.zeit.minutes == 60 && "25 WLC".equals(z3.brandt.zeit.priceText)
                        && z3.brandt.zeit.remainingSeconds == 1800, "Farmwelt-Stand nicht übernommen: " + Views.GSON.toJson(z3.brandt.zeit));
                check(button(ctx, "Kaufen · 25 WLC", false).equals("aktiv"), "Kaufen-Knopf fehlt: " + labels(ctx));
                ctx.takeScreenshot("brandt-03b-zeit-angebot");
                ctx.waitTicks(20);   // Doppelklick-Schutz (1 s) nach dem Versuch oben
                press(ctx, "Kaufen · 25 WLC", false);
                ctx.waitTicks(10);
                Views.View z4 = (Views.View) ctx.computeOnClient(mc -> field(mc.screen, "view"));
                check(bought.get() == 1 && !z4.error && z4.message.contains("gekauft"), "Zeitkauf: " + bought.get() + " · " + z4.message);
                check(button(ctx, "Kaufen · 25 WLC", false).equals("inaktiv"), "Nach dem Kauf noch einmal kaufbar");
                // Seit bd798e7 schickt die Farmwelt die Erfolgszeile selbst (buyJson); der Markt meldet nur im Fenster –
                // die nachgestellte Farmwelt hier schreibt nichts in den Chat, also darf die Zeile nicht (doppelt) vom Markt kommen
                check(!chatHas("Farmwelt-Zeit gekauft"), "Zeitkauf-Erfolg doppelt im Chat (Markt meldet zusätzlich zur Farmwelt)");
            } finally {
                TestHooks.farmweltStatus = null;
                TestHooks.farmweltBuy = null;
            }

            // 8) Laden normal geöffnet: Reiter „Kaufen“
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
            sp.getServer().runCommand("markt laden oeffnen materiallager @p");
            ctx.waitFor(mc -> mc.screen instanceof LadenScreen, 100);
            check("kaufen".equals(ctx.computeOnClient(mc -> field(mc.screen, "tab"))), "Laden startet nicht auf Kaufen");
            ctx.setScreen(() -> null);
            ctx.waitTicks(5);
        }
        CHAT.clear();
    }

    private static ItemStack named(ItemStack s, String name) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return s;
    }

    /** Wie die Werkstatt im Chat aussah (Client vor 0.7.0). */
    private void chat(ClientGameTestContext ctx) {
        TestWorldSave save;
        long fee1, fee3;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            save = sp.getWorldSave();
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule show_advancement_messages false");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Werkstatt-Test");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Event-Schnellstart hat die Economy nicht aktiviert");
            check(sp.getServer().computeOnServer(s -> MarktRuntime.config().werkstatt.enabled && MarktRuntime.config().werkstatt.onlyAtNpc
                    && MarktRuntime.config().werkstatt.minutes == 60 && MarktRuntime.config().werkstatt.maxOrders == 3), "Standardwerte der Werkstatt");
            // Prüfstück: Diamantspitzhacke, 700/1561 abgenutzt, Effizienz IV + Haltbarkeit III, eigener Name, Beschreibung, Amboss-Kosten 3
            original = sp.getServer().computeOnServer(s -> {
                Economy.pay(player(s), Money.ofCoins(100), "test", "Startkapital");
                var ench = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
                pick.enchant(ench.getOrThrow(Enchantments.EFFICIENCY), 4);
                pick.enchant(ench.getOrThrow(Enchantments.UNBREAKING), 3);
                pick.set(DataComponents.CUSTOM_NAME, Component.literal("Brandts Prüfstück"));
                pick.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Seit 1987 im Eis"))));
                pick.set(DataComponents.REPAIR_COST, 3);
                pick.setDamageValue(700);
                player(s).setItemInHand(InteractionHand.MAIN_HAND, pick);
                return Stacks.toJson(s.registryAccess(), pick);
            });
            fee1 = sp.getServer().computeOnServer(s -> MarktRuntime.config().werkstatt.fee("minecraft:diamond_pickaxe", 700, 1561, true));
            check(fee1 == 36, "Gebühr der Spitzhacke: " + fee1 + " (erwartet 3,6)");

            // 1) Nicht bei Brandt: abgelehnt, die Spitzhacke bleibt in der Hand
            long bal0 = balance(sp);
            command(ctx, "werkstatt abgeben konto");
            ctx.waitTicks(5);
            check(sp.getServer().computeOnServer(s -> player(s).getMainHandItem().is(Items.DIAMOND_PICKAXE)), "Abseits von Brandt wurde abgegeben");
            check(orders(sp) == 0 && balance(sp) == bal0, "Abseits von Brandt: Auftrag oder Abbuchung");
            check(chatHas("Abgeben geht nur bei mir"), "Keine Ablehnung abseits von Brandt: " + chatText());

            // 2) Storyteller-NPC öffnet die Werkstatt (Konsole), 3) Preis nennen
            sp.getServer().runCommand("markt werkstatt oeffnen @p");
            ctx.waitTicks(5);
            check(chatHas("Brandts Werkstatt"), "Werkstatt-Übersicht fehlt: " + chatText());
            check(ctx.computeOnClient(mc -> mc.screen == null), "Alter Client: Fenster statt Chat-Menü");
            CHAT.clear();
            command(ctx, "werkstatt abgeben");
            ctx.waitTicks(5);
            check(chatHas("zu 45 % abgenutzt, verzaubert") && chatHas("fertig in 60 Min"), "Angebot: " + chatText());
            String pay = click("Abgeben – ");
            check(pay != null && pay.startsWith("/werkstatt abgeben konto "), "Knopf „Abgeben“ fehlt: " + chatText());
            showChat(ctx, "werkstatt-01-angebot");

            // 4) Klick: Gebühr vom Konto, Spitzhacke liegt in der Werkstatt
            clickCommand(ctx, pay);
            ctx.waitTicks(5);
            check(balance(sp) == bal0 - fee1, "Gebühr nicht abgezogen: " + bal0 + " → " + balance(sp));
            check(sp.getServer().computeOnServer(s -> player(s).getMainHandItem().isEmpty()), "Spitzhacke noch in der Hand");
            String first = sp.getServer().computeOnServer(s -> {
                Werkstatt.Auftrag a = kunde(s).auftraege.getFirst();
                return a.fee + "/" + (a.readyAt - a.created) + "/" + a.item.equals(Stacks.toJson(s.registryAccess(), Stacks.fromJson(s.registryAccess(), a.item)));
            });
            check(first.equals("36/3600000/true"), "Auftrag 1: " + first);
            check(ctx.computeOnClient(mc -> mc.screen == null), "Klick hat eine Rückfrage geöffnet");

            // 5) Werkstattmarke (Schicht geleistet): derselbe Schlüssel zählt nur einmal
            String grant = sp.getServer().computeOnServer(s -> MarktWerkstatt.giveToken(player(s).getUUID(), "Spieler", "icebreaker:test-1") + "/"
                    + MarktWerkstatt.giveToken(player(s).getUUID(), "Spieler", "icebreaker:test-1") + "/" + MarktWerkstatt.tokens(player(s).getUUID()));
            check(grant.equals("1/0/1"), "Marke: " + grant);
            sp.getServer().runOnServer(s -> {
                ItemStack sword = new ItemStack(Items.IRON_SWORD);
                sword.setDamageValue(100);
                player(s).setItemInHand(InteractionHand.MAIN_HAND, sword);
            });
            CHAT.clear();
            command(ctx, "werkstatt abgeben");
            ctx.waitTicks(5);
            check(chatHas("Werkstattmarke einlösen?"), "Brandt fragt nicht nach der Marke: " + chatText());
            String yes = click("Ja");
            check(yes != null && yes.startsWith("/werkstatt abgeben marke "), "Knopf „Ja“ fehlt: " + chatText());
            showChat(ctx, "werkstatt-02-marke");
            long bal1 = balance(sp);
            clickCommand(ctx, yes);
            ctx.waitTicks(5);
            check(balance(sp) == bal1, "Mit Marke wurde trotzdem abgebucht");
            String second = sp.getServer().computeOnServer(s -> kunde(s).auftraege.size() + "/" + kunde(s).marken + "/" + kunde(s).auftraege.get(1).marke
                    + "/" + kunde(s).auftraege.get(1).fee);
            check(second.equals("2/0/true/0"), "Auftrag 2 mit Marke: " + second);

            // 6) Dritter Auftrag bezahlt, der vierte scheitert am Limit
            sp.getServer().runOnServer(s -> {
                ItemStack boots = new ItemStack(Items.LEATHER_BOOTS);
                boots.setDamageValue(20);
                player(s).setItemInHand(InteractionHand.MAIN_HAND, boots);
            });
            fee3 = sp.getServer().computeOnServer(s -> MarktRuntime.config().werkstatt.fee("minecraft:leather_boots", 20, 65, false));
            command(ctx, "werkstatt abgeben konto");
            ctx.waitTicks(5);
            check(orders(sp) == 3 && balance(sp) == bal1 - fee3, "Auftrag 3: " + orders(sp) + " Aufträge, Konto " + balance(sp));
            sp.getServer().runOnServer(s -> {
                ItemStack helm = new ItemStack(Items.GOLDEN_HELMET);
                helm.setDamageValue(10);
                player(s).setItemInHand(InteractionHand.MAIN_HAND, helm);
            });
            long bal2 = balance(sp);
            CHAT.clear();
            command(ctx, "werkstatt abgeben konto");
            ctx.waitTicks(5);
            check(orders(sp) == 3 && balance(sp) == bal2, "Vierter Auftrag wurde angenommen");
            check(sp.getServer().computeOnServer(s -> player(s).getMainHandItem().is(Items.GOLDEN_HELMET)), "Helm nicht mehr in der Hand");
            check(chatHas("schon 3 Teile"), "Keine Meldung zum Limit: " + chatText());
            // unbeschädigt: abgelehnt
            sp.getServer().runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE)));
            CHAT.clear();
            command(ctx, "werkstatt abgeben");
            ctx.waitTicks(5);
            check(chatHas("unbeschädigte Teile nehme ich nicht an"), "Unbeschädigtes Teil nicht abgelehnt: " + chatText());
            sp.getServer().runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));

            // 7) Zu früh abholen: nichts
            CHAT.clear();
            command(ctx, "werkstatt abholen");
            ctx.waitTicks(5);
            check(chatHas("Noch nichts fertig") && orders(sp) == 3, "Zu früh abgeholt: " + chatText());
            command(ctx, "werkstatt liste");
            ctx.waitTicks(5);
            showChat(ctx, "werkstatt-03-liste");
        }

        // 8) Welt neu öffnen (wie ein Serverneustart): Aufträge sind noch da
        try (TestSingleplayerContext sp = save.open()) {
            sp.getClientLevel().waitForChunksRender();
            ctx.waitTicks(40);
            String kept = sp.getServer().computeOnServer(s -> {
                Werkstatt.Kunde k = kunde(s);
                return k.auftraege.size() + "/" + k.marken + "/" + k.auftraege.getFirst().item.equals(original);
            });
            check(kept.equals("3/0/true"), "Nach dem Neu-Öffnen: " + kept);
            CHAT.clear();
            sp.getServer().runOnServer(s -> WerkstattTexte.menu(player(s), false));
            ctx.waitTicks(5);
            check(chatHas("Aufträge (3/") && !chatHas("Werkstattmarken:"), "Übersicht nach dem Neu-Öffnen: " + chatText());

            // 9) Wartezeit im Test verkürzt: Spitzhacke und Schwert sind fertig → Meldung im Chat (einmal)
            CHAT.clear();
            sp.getServer().runOnServer(s -> {
                long now = MarktRuntime.now();
                kunde(s).auftraege.get(0).readyAt = now - 1;
                kunde(s).auftraege.get(1).readyAt = now - 1;
            });
            ctx.waitTicks(130);
            check(chatHas("Deine Spitzhacke ist fertig – hol sie im Materiallager ab."), "Fertigmeldung Spitzhacke: " + chatText());
            check(chatHas("Dein Schwert ist fertig – hol es im Materiallager ab."), "Fertigmeldung Schwert: " + chatText());
            check(!chatHas("Deine Stiefel"), "Stiefel gemeldet, obwohl nicht fertig");
            String notified = sp.getServer().computeOnServer(s -> kunde(s).auftraege.stream().map(a -> String.valueOf(a.notified)).toList().toString());
            check(notified.equals("[true, true, false]"), "Gemeldet: " + notified);
            showChat(ctx, "werkstatt-04-fertig");
            int lines = CHAT.size();
            ctx.waitTicks(120);
            check(!chatAfter(lines, "ist fertig"), "Fertigmeldung wiederholt sich");

            // 10) Nach dem Neustart erst wieder zu Brandt
            CHAT.clear();
            command(ctx, "werkstatt abholen");
            ctx.waitTicks(5);
            check(chatHas("Abholen geht nur bei mir") && orders(sp) == 3, "Abholen ohne Brandt: " + chatText());

            // 11) Bei Brandt (über seinen Laden), Inventar voll: alles bleibt sicher liegen
            sp.getServer().runCommand("markt werkstatt oeffnen @p");
            sp.getServer().runOnServer(s -> {
                var inv = player(s).getInventory();
                for (int i = 0; i < inv.getNonEquipmentItems().size(); i++) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            });
            CHAT.clear();
            command(ctx, "werkstatt abholen");
            ctx.waitTicks(5);
            check(chatHas("Inventar ist voll") && orders(sp) == 3, "Volles Inventar: " + orders(sp) + " · " + chatText());
            sp.getServer().runOnServer(s -> {
                var inv = player(s).getInventory();
                for (int i = 0; i < inv.getNonEquipmentItems().size(); i++) inv.setItem(i, ItemStack.EMPTY);
            });
            CHAT.clear();
            String pick = click0(ctx, sp);
            check(pick.equals("ok"), pick);
            showChat(ctx, "werkstatt-05-abgeholt");

            // 12) Admin gibt den letzten Auftrag (Stiefel) unrepariert zurück und erstattet die Gebühr
            long bal3 = balance(sp);
            String name = sp.getServer().computeOnServer(s -> player(s).getGameProfile().name());
            sp.getServer().runCommand("markt werkstatt admin liste");
            String liste = sp.getServer().computeOnServer(s -> WerkstattAdmin.adminList().stream().map(Component::getString).toList().toString());
            check(liste.contains("Brandts Werkstatt: 1 offene Aufträge") && liste.contains(name + ": 1 Aufträge · 0 Marken"), "Admin-Liste: " + liste);
            sp.getServer().runCommand("markt werkstatt admin zurueckgeben " + name);
            ctx.waitTicks(5);
            check(balance(sp) == bal3 + fee3, "Gebühr nicht erstattet: " + bal3 + " → " + balance(sp) + " (Gebühr " + fee3 + ")");
            String boots = sp.getServer().computeOnServer(s -> {
                var inv = player(s).getInventory();
                for (ItemStack st : inv.getNonEquipmentItems()) if (st.is(Items.LEATHER_BOOTS)) return st.getDamageValue() + "";
                return "fehlt";
            });
            check(boots.equals("20") && orders(sp) == 0, "Stiefel zurück: " + boots + ", Aufträge " + orders(sp));

            // 13) Admin: Marken setzen und „fertig“ für einen neuen Auftrag
            sp.getServer().runCommand("markt werkstatt admin marken " + name + " 2");
            sp.getServer().runOnServer(s -> {
                ItemStack bow = new ItemStack(Items.BOW);
                bow.setDamageValue(50);
                player(s).setItemInHand(InteractionHand.MAIN_HAND, bow);
            });
            command(ctx, "werkstatt abgeben marke");
            ctx.waitTicks(5);
            check(orders(sp) == 1 && sp.getServer().computeOnServer(s -> kunde(s).marken) == 1
                    && sp.getServer().computeOnServer(s -> WerkstattService.tokens(player(s).getUUID())) == 1, "Bogen mit Marke");
            sp.getServer().runCommand("markt werkstatt admin fertig " + name);
            CHAT.clear();
            ctx.waitTicks(130);
            check(chatHas("Dein Bogen ist fertig – hol ihn im Materiallager ab."), "Admin „fertig“: " + chatText());
            command(ctx, "werkstatt abholen");
            ctx.waitTicks(5);
            String bow = sp.getServer().computeOnServer(s -> player(s).getMainHandItem().is(Items.BOW) ? "Hand" : String.valueOf(
                    player(s).getInventory().getNonEquipmentItems().stream().filter(st -> st.is(Items.BOW)).map(ItemStack::getDamageValue).toList()));
            check(bow.equals("[0]") || bow.equals("Hand"), "Bogen: " + bow);
            check(orders(sp) == 0, "Bogen-Auftrag offen");
        }
    }

    /** Fertige Teile abholen und prüfen: gleiche Daten wie abgegeben, nur volle Haltbarkeit. */
    private String click0(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        command(ctx, "werkstatt abholen");
        ctx.waitTicks(5);
        return sp.getServer().computeOnServer(s -> {
            ServerPlayer p = player(s);
            ItemStack pick = ItemStack.EMPTY, sword = ItemStack.EMPTY;
            for (ItemStack st : p.getInventory().getNonEquipmentItems()) {
                if (st.is(Items.DIAMOND_PICKAXE)) pick = st;
                if (st.is(Items.IRON_SWORD)) sword = st;
            }
            if (pick.isEmpty() || sword.isEmpty()) return "nicht abgeholt: Spitzhacke " + !pick.isEmpty() + ", Schwert " + !sword.isEmpty();
            if (pick.getDamageValue() != 0 || sword.getDamageValue() != 0) return "nicht repariert: " + pick.getDamageValue() + "/" + sword.getDamageValue();
            Integer cost = pick.get(DataComponents.REPAIR_COST);
            if (cost == null || cost != 3) return "Amboss-Kosten verändert: " + cost;
            var ench = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            if (pick.getEnchantments().getLevel(ench.getOrThrow(Enchantments.EFFICIENCY)) != 4
                    || pick.getEnchantments().getLevel(ench.getOrThrow(Enchantments.UNBREAKING)) != 3) return "Verzauberungen verändert: " + pick.getEnchantments();
            if (!"Brandts Prüfstück".equals(pick.getHoverName().getString())) return "Name verändert: " + pick.getHoverName().getString();
            // alles andere exakt gleich: Vorlage mit Haltbarkeit 0
            ItemStack expected = Stacks.fromJson(s.registryAccess(), original);
            if (expected.isEmpty()) return "Vorlage fehlt";
            expected.setDamageValue(0);
            if (!ItemStack.isSameItemSameComponents(expected, pick)) return "Komponenten verändert: " + pick.getComponentsPatch() + " statt " + expected.getComponentsPatch();
            if (kunde(s).auftraege.size() != 1) return "Aufträge nach dem Abholen: " + kunde(s).auftraege.size();
            return "ok";
        });
    }

    // ------------------------------------------------------------------ Hilfen

    /** Feld eines Fensters lesen (auch aus Oberklassen). */
    static Object field(Object o, String name) {
        for (Class<?> c = o == null ? null : o.getClass(); c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (!f.getName().equals(name)) continue;   // sonst weiter in der Oberklasse
                try {
                    f.setAccessible(true);
                    return f.get(o);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        return null;
    }

    /** Aktion schicken wie das Fenster (auch gefälschte, um die Prüfungen des Servers zu testen). */
    static void action(ClientGameTestContext ctx, Views.Action a) {
        a.screen = "laden";
        ctx.runOnClient(mc -> ClientPlayNetworking.send(new Payloads.Action(Views.GSON.toJson(a))));
    }

    /** Alle Knopf-Beschriftungen im offenen Fenster (für Fehlermeldungen). */
    static String labels(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> {
            List<String> out = new ArrayList<>();
            if (mc.screen != null) for (var c : mc.screen.children()) if (c instanceof AbstractButton b) out.add(b.getMessage().getString() + (b.active ? "" : "(aus)"));
            return out.toString();
        });
    }

    /** Knopf im offenen Fenster: „aktiv“, „inaktiv“ oder „fehlt“. */
    static String button(ClientGameTestContext ctx, String label, boolean prefix) {
        return ctx.computeOnClient(mc -> mc.screen == null ? "fehlt" : buttonIn(mc.screen.children(), label, prefix));
    }

    private static String buttonIn(List<? extends GuiEventListener> children, String label, boolean prefix) {
        String found = "fehlt";
        for (var child : children) {
            if (child instanceof AbstractButton b && b.visible) {
                String text = b.getMessage().getString();
                if (prefix ? text.startsWith(label) : text.equals(label)) {
                    if (b.active) return "aktiv";
                    found = "inaktiv";
                }
            }
            if (child instanceof ContainerEventHandler c) {
                String r = buttonIn(c.children(), label, prefix);
                if (r.equals("aktiv")) return r;
                if (r.equals("inaktiv")) found = r;
            }
        }
        return found;
    }

    static void press(ClientGameTestContext ctx, String label, boolean prefix) {
        boolean ok = ctx.computeOnClient(mc -> mc.screen != null && pressIn(mc.screen.children(), label, prefix));
        if (!ok) throw new AssertionError("Knopf nicht gefunden: " + label + (prefix ? "…" : ""));
    }

    private static boolean pressIn(List<? extends GuiEventListener> children, String label, boolean prefix) {
        for (var child : children) {
            if (child instanceof AbstractButton b && b.visible && b.active) {
                String text = b.getMessage().getString();
                if (prefix ? text.startsWith(label) : text.equals(label)) {
                    b.onPress(new KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0));
                    return true;
                }
            }
            if (child instanceof ContainerEventHandler c && pressIn(c.children(), label, prefix)) return true;
        }
        return false;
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
            String c = find(CHAT.get(i), label);
            if (c != null) return c;
        }
        return null;
    }

    private static String find(Component c, String label) {
        if (c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand rc && c.getString().startsWith("[" + label)) return rc.command();
        for (Component s : c.getSiblings()) {
            String r = find(s, label);
            if (r != null) return r;
        }
        return null;
    }

    private static boolean chatHas(String text) {
        for (Component c : CHAT) if (c.getString().contains(text)) return true;
        return false;
    }

    private static boolean chatAfter(int from, String text) {
        for (int i = from; i < CHAT.size(); i++) if (CHAT.get(i).getString().contains(text)) return true;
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

    private static int orders(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> {
            Werkstatt.Kunde k = MarktRuntime.data().werkstatt.get(player(s).getUUID().toString());
            return k == null ? 0 : k.auftraege.size();
        });
    }

    private static Werkstatt.Kunde kunde(MinecraftServer s) {
        return MarktRuntime.data().werkstatt.get(player(s).getUUID().toString());
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
}
