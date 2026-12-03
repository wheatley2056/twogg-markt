package de.twogg.markt.test;

import com.mojang.authlib.GameProfile;
import de.twogg.economy.api.Economy;
import de.twogg.economy.core.Money;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.content.ModContent;
import de.twogg.markt.core.Box;
import de.twogg.markt.core.Plot;
import de.twogg.markt.core.Offer;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Views;
import de.twogg.markt.server.AdminService;
import de.twogg.markt.server.Sessions;
import de.twogg.markt.server.ShopService;
import de.twogg.markt.server.Snapshots;
import de.twogg.markt.server.StallService;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * Seit 0.6.1: Stand kaufen wie ein normaler Spieler (Welt ohne Cheats, also kein Admin) – die Verkaufstheke liegt danach
 * im Inventar, auf dem Server und am Client, auch nach einigen Sekunden und nach dem Neu-Betreten der Welt. Ein
 * abgelehnter Aufstellversuch (außerhalb des eigenen Stands) lässt die Theke am Client nicht mehr verschwinden;
 * aufstellen im eigenen Stand klappt (auch auf der Schneedecke). Danach Stand öffnen/schließen: Besitzer schließt
 * (Schleichen + Rechtsklick aufs Standschild) → Kunde kann nicht kaufen, Hologramm und Übersicht zeigen es, der Besitzer
 * räumt weiter ein → „Stand öffnen“ an der Theke → Kauf klappt.
 */
public final class StandkaufClientTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // Seit 0.7.0.s1: Mindestabstand zwischen Aktionen aus – Tests schicken mehrere Aktionen im selben Tick
        de.twogg.markt.server.Sessions.ACTIONS.gapMs = 0;
        TestWorldSave save;
        BlockPos base;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            save = sp.getWorldSave();
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("time set noon");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("gamerule show_advancement_messages false");
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Standkauf-Test");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Event-Schnellstart hat die Economy nicht aktiviert");
            check(!sp.getServer().computeOnServer(s -> AdminService.isAdmin(player(s))), "Testspieler darf kein Admin sein");
            base = ctx.computeOnClient(mc -> mc.player.blockPosition());
            BlockPos b0 = base;
            // Schneedecke wie im Winterland
            sp.getServer().runCommand("fill " + (base.getX() - 12) + " " + base.getY() + " " + (base.getZ() - 12) + " "
                    + (base.getX() + 12) + " " + base.getY() + " " + (base.getZ() + 12) + " minecraft:snow replace minecraft:air");
            // Stand (wie mit dem Marktplaner eingezeichnet) und Schild davor
            BlockPos sign = base.offset(0, 0, 2);
            sp.getServer().runOnServer(s -> {
                Plot p = new Plot();
                p.id = "lebkuchen";
                p.name = "Lebkuchenstand";
                p.box = Box.of("minecraft:overworld", b0.getX() - 2, b0.getY(), b0.getZ() + 3, b0.getX() + 2, b0.getY() + 4, b0.getZ() + 7);
                MarktRuntime.data().plots.put(p.id, p);
                Snapshots.take(p);
                MarktRuntime.markDirty();
                s.overworld().setBlockAndUpdate(sign,
                        ModContent.STALL_SIGN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
                Economy.pay(player(s), Money.ofCoins(100), "test", "Startkapital");
            });
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 25");
            ctx.waitTicks(20);
            sp.getClientLevel().waitForChunksRender();

            // 1) Schild anklicken, Stand kaufen
            ctx.getInput().pressKey(options -> options.keyUse);
            ctx.waitFor(mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("MarketScreen"), 100);
            ctx.waitTicks(10);
            press(ctx, "Kaufen", true);
            ctx.waitTicks(3);
            // 0.7.0.s1: Vormieter, dessen Miete gerade abgelaufen ist (der Ablauf-Takt kam noch nicht), mit 5,5 WLC in der Kasse
            // 0.7.1.s1: und mit Ware in einer Kiste im Stand
            BlockPos oldChest = b0.offset(-1, 0, 7);
            sp.getServer().runOnServer(s -> {
                Plot p = MarktRuntime.data().plots.get("lebkuchen");
                p.owner = OLD_OWNER;
                p.ownerName = "Altmieter";
                p.rentedUntil = MarktRuntime.now() - 1000;
                p.periodPaid = 10;
                p.till = 55;
                s.overworld().setBlockAndUpdate(oldChest, Blocks.CHEST.defaultBlockState());
                ((ChestBlockEntity) s.overworld().getBlockEntity(oldChest)).setItem(0, new ItemStack(Items.PUMPKIN_PIE, 7));
            });
            press(ctx, "Wirklich kaufen", true);
            ctx.waitTicks(15);
            ctx.takeScreenshot("standkauf-01-gekauft");
            boolean owned = sp.getServer().computeOnServer(s -> {
                Plot p = MarktRuntime.data().plots.get("lebkuchen");
                return p.isOwner(player(s).getUUID().toString(), MarktRuntime.now()) && p.bought;
            });
            check(owned, "Stand wurde nicht gekauft");
            // 0.7.0.s1: Die alte Kasse geht an den Vormieter (offline: vorgemerkt), nie an den neuen Besitzer
            String till = sp.getServer().computeOnServer(s -> {
                Plot p = MarktRuntime.data().plots.get("lebkuchen");
                var pend = MarktRuntime.data().pending.get(OLD_OWNER);
                return p.till + ":" + (pend == null ? -1 : pend.amount);
            });
            check(till.equals("0:55"), "Alte Standkasse an den Vormieter (Kasse:vorgemerkt): " + till);
            // 0.7.1.s1: Die Ware des Vormieters liegt in seinem Abholfach, die Kiste ist für den neuen Besitzer leer
            String goods = sp.getServer().computeOnServer(s -> {
                int left = ((ChestBlockEntity) s.overworld().getBlockEntity(oldChest)).countItem(Items.PUMPKIN_PIE);
                var box = MarktRuntime.data().pickup.get(OLD_OWNER);
                int stashed = 0;
                if (box != null) for (var j : box) stashed += Stacks.fromJson(s.registryAccess(), j).getCount();
                s.overworld().setBlockAndUpdate(oldChest, Blocks.AIR.defaultBlockState());
                return left + ":" + stashed;
            });
            check(goods.equals("0:7"), "Ware des Vormieters (Kiste:Abholfach): " + goods);
            counters(ctx, sp, 1, "direkt nach dem Kauf");
            press(ctx, "Fertig", false);
            ctx.waitFor(mc -> mc.screen == null, 100);

            // 2) Einige Sekunden warten – die Theke bleibt (Server und Client)
            ctx.waitTicks(120);
            counters(ctx, sp, 1, "6 Sekunden nach dem Kauf");

            // Theke in die Hand (Hotbar-Taste wie ein Spieler)
            int slot = ctx.computeOnClient(mc -> slotOf(mc));
            check(slot >= 0 && slot < 9, "Theke liegt nicht in der Hotbar: Slot " + slot);
            ctx.getInput().pressKey(options -> options.keyHotbarSlots[slot]);
            ctx.waitTicks(5);
            check(ctx.computeOnClient(mc -> mc.player.getMainHandItem().is(ModContent.COUNTER_ITEM)), "Theke nicht in der Hand");

            // 3) Aufstellen außerhalb des eigenen Stands: abgelehnt, die Theke bleibt auch am Client sichtbar
            BlockPos outside = base.offset(1, 0, 1);
            aim(ctx, outside);
            ctx.getInput().pressKey(options -> options.keyUse);
            ctx.waitTicks(20);
            boolean placedOutside = sp.getServer().computeOnServer(s -> s.overworld().getBlockState(outside).is(ModContent.COUNTER)
                    || s.overworld().getBlockState(outside.above()).is(ModContent.COUNTER));
            check(!placedOutside, "Theke wurde außerhalb des Stands aufgestellt");
            ctx.takeScreenshot("standkauf-02-abgelehnt-theke-noch-da");
            counters(ctx, sp, 1, "nach abgelehntem Aufstellen außerhalb");
            ctx.waitTicks(60);
            counters(ctx, sp, 1, "3 Sekunden nach abgelehntem Aufstellen");
        }

        // 4) Welt verlassen und neu betreten (wie ein Relog): die Theke ist noch da
        try (TestSingleplayerContext sp = save.open()) {
            sp.getClientLevel().waitForChunksRender();
            ctx.waitTicks(40);
            counters(ctx, sp, 1, "nach dem Neu-Betreten der Welt");

            // 5) Im eigenen Stand auf die Schneedecke stellen
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 1.5) + " 0 40");
            ctx.waitTicks(20);
            int slot = ctx.computeOnClient(mc -> slotOf(mc));
            check(slot >= 0 && slot < 9, "Theke liegt nicht in der Hotbar: Slot " + slot);
            ctx.getInput().pressKey(options -> options.keyHotbarSlots[slot]);
            ctx.waitTicks(5);
            BlockPos inside = base.offset(0, 0, 4);
            aim(ctx, inside);
            ctx.getInput().pressKey(options -> options.keyUse);
            ctx.waitTicks(20);
            boolean placed = sp.getServer().computeOnServer(s -> s.overworld().getBlockState(inside).is(ModContent.COUNTER));
            check(placed, "Theke ließ sich im eigenen Stand nicht aufstellen");
            counters(ctx, sp, 0, "nach dem Aufstellen");
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 20");
            ctx.waitTicks(20);
            ctx.takeScreenshot("standkauf-03-theke-steht");

            // 6) Stand öffnen/schließen (seit 0.6.1): Ware und Angebot, ein Kunde kauft nur bei geöffnetem Stand
            BlockPos chest = base.offset(1, 0, 6);
            sp.getServer().runOnServer(s -> {
                ServerLevel l = s.overworld();
                l.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
                if (l.getBlockEntity(chest) instanceof ChestBlockEntity c) c.setItem(0, new ItemStack(Items.COOKIE, 20));
                Plot p = MarktRuntime.data().plots.get("lebkuchen");
                Offer o = new Offer();
                o.id = "o1";
                o.item = Stacks.toJson(s.registryAccess(), new ItemStack(Items.COOKIE));
                o.name = "Keks";
                o.count = 4;
                o.price = 10;
                p.offers.add(o);
                Economy.pay(kunde(s), Money.ofCoins(20), "test", "Taschengeld");
            });
            check(customerBuys(sp, inside) == 4, "Kauf bei geöffnetem Stand");

            // Besitzer schließt: Schleichen + Rechtsklick mit leerer Hand aufs Standschild
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() + 0.5) + " 0 25");
            ctx.waitTicks(10);
            ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(8));
            ctx.waitTicks(3);
            check(ctx.computeOnClient(mc -> mc.player.getMainHandItem().isEmpty()), "Hand nicht leer");
            BlockPos hitSign = ctx.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult bh ? bh.getBlockPos() : null);
            check(base.offset(0, 0, 2).equals(hitSign), "Fadenkreuz trifft das Standschild nicht: " + hitSign);
            ctx.getInput().holdShift();
            ctx.waitTicks(3);
            ctx.getInput().pressKey(options -> options.keyUse);
            ctx.waitTicks(5);
            ctx.getInput().releaseShift();
            ctx.waitTicks(10);
            check(!sp.getServer().computeOnServer(s -> MarktRuntime.data().plots.get("lebkuchen").shopOpen),
                    "Schleichen + Rechtsklick aufs Schild hat den Stand nicht geschlossen");
            check(ctx.computeOnClient(mc -> mc.screen == null), "Beim Schließen übers Schild ging ein Fenster auf");
            check(customerBuys(sp, inside) == 0, "Kunde konnte am geschlossenen Stand kaufen");
            int stock = sp.getServer().computeOnServer(s -> ((ChestBlockEntity) s.overworld().getBlockEntity(chest)).countItem(Items.COOKIE));
            check(stock == 16, "Lager nach Kauf-Versuch am geschlossenen Stand: " + stock);
            // Hologramm über dem Stand: GESCHLOSSEN
            String holo = sp.getServer().computeOnServer(s -> {
                Plot p = MarktRuntime.data().plots.get("lebkuchen");
                var e = s.overworld().getEntity(java.util.UUID.fromString(p.hologram));
                return e instanceof net.minecraft.world.entity.Display.TextDisplay td ? td.getText().getString() : "";
            });
            check(holo.contains("GESCHLOSSEN"), "Hologramm zeigt nicht GESCHLOSSEN: " + holo);
            sp.getServer().runCommand("tp @p " + (base.getX() + 0.5) + " " + base.getY() + " " + (base.getZ() - 3.5) + " 0 -12");
            ctx.waitTicks(20);
            ctx.takeScreenshot("standkauf-04-geschlossen-hologramm");

            // Standübersicht (/markt): „zu“ in der Liste, GESCHLOSSEN im Detail
            sp.getServer().runOnServer(s -> StallService.open(player(s), "lebkuchen"));
            ctx.waitFor(mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("MarketScreen"), 100);
            ctx.waitTicks(10);
            ctx.takeScreenshot("standkauf-05-uebersicht-zu");
            press(ctx, "Mein Stand", false);
            ctx.waitTicks(5);
            ctx.takeScreenshot("standkauf-06-mein-stand-geschlossen");
            press(ctx, "Fertig", false);
            ctx.waitFor(mc -> mc.screen == null, 100);

            // Besitzer räumt am geschlossenen Stand weiter ein und öffnet an der Theke (steht davor)
            sp.getServer().runCommand("tp @p " + (base.getX() + 1.5) + " " + base.getY() + " " + (base.getZ() + 2.5) + " 0 20");
            ctx.waitTicks(10);
            sp.getServer().runOnServer(s -> {
                ServerPlayer p = player(s);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 1));
                ShopService.open(p, inside);
            });
            ctx.waitFor(mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("ShopScreen"), 100);
            ctx.waitTicks(5);
            ctx.takeScreenshot("standkauf-07a-theke-geschlossen");
            press(ctx, "Verwalten", false);
            ctx.waitTicks(5);
            type(ctx, "Preis", "1");
            type(ctx, "Stück", "1");
            press(ctx, "Anbieten", false);
            ctx.waitTicks(10);
            ctx.takeScreenshot("standkauf-07-theke-geschlossen-einraeumen");
            int offers = sp.getServer().computeOnServer(s -> MarktRuntime.data().plots.get("lebkuchen").offers.size());
            check(offers == 2, "Besitzer konnte am geschlossenen Stand kein Angebot anlegen: " + offers);
            press(ctx, "Stand öffnen", false);
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> MarktRuntime.data().plots.get("lebkuchen").shopOpen), "„Stand öffnen“ hat nicht geöffnet");
            ctx.takeScreenshot("standkauf-08-theke-geoeffnet");
            press(ctx, "Fertig", false);
            ctx.waitFor(mc -> mc.screen == null, 100);
            check(customerBuys(sp, inside) == 4, "Kauf nach dem Öffnen");
            sp.getServer().runOnServer(s -> StallService.open(player(s), "lebkuchen"));
            ctx.waitFor(mc -> mc.screen != null && mc.screen.getClass().getSimpleName().equals("MarketScreen"), 100);
            ctx.waitTicks(10);
            ctx.takeScreenshot("standkauf-09-uebersicht-offen");
            press(ctx, "Fertig", false);
            ctx.waitFor(mc -> mc.screen == null, 100);
        }
    }

    private static FakePlayer kunde(MinecraftServer s) {
        return FakePlayer.get(s.overworld(), new GameProfile(java.util.UUID.nameUUIDFromBytes("kunde".getBytes()), "Kunde"));
    }

    /** Ein zweiter Spieler kauft einmal das erste Angebot; liefert, wie viele Kekse er dabei bekommen hat. */
    private static int customerBuys(TestSingleplayerContext sp, BlockPos counter) {
        return sp.getServer().computeOnServer(s -> {
            FakePlayer f = kunde(s);
            f.setPos(counter.getX() + 0.5, counter.getY(), counter.getZ() - 1.5);
            int before = f.getInventory().countItem(Items.COOKIE);
            Plot p = MarktRuntime.data().plots.get("lebkuchen");
            Sessions.open(f, "shop", counter, ModContent.COUNTER, p.id);
            Views.Action act = Views.Action.of("buy");
            act.screen = "shop";
            act.id = "o1";
            act.count = 1;
            ShopService.handle(f, act);
            return f.getInventory().countItem(Items.COOKIE) - before;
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

    /** Auf die Schneedecke eines Blocks zielen (Mitte der Oberseite) und prüfen, dass das Fadenkreuz ihn trifft. */
    private static void aim(ClientGameTestContext ctx, BlockPos pos) {
        float[] rot = ctx.computeOnClient(mc -> {
            var eye = mc.player.getEyePosition();
            double dx = pos.getX() + 0.5 - eye.x, dy = pos.getY() + 0.1 - eye.y, dz = pos.getZ() + 0.5 - eye.z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            return new float[]{yaw, pitch};
        });
        ctx.getInput().lookAt(rot[0], rot[1]);
        ctx.waitTicks(5);
        BlockPos hit = ctx.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult bh ? bh.getBlockPos() : null);
        check(pos.equals(hit), "Fadenkreuz trifft " + hit + " statt " + pos);
    }

    private static int slotOf(Minecraft mc) {
        var items = mc.player.getInventory().getNonEquipmentItems();
        for (int i = 0; i < items.size(); i++) if (items.get(i).is(ModContent.COUNTER_ITEM)) return i;
        return -1;
    }

    private static void counters(ClientGameTestContext ctx, TestSingleplayerContext sp, int want, String when) {
        int server = sp.getServer().computeOnServer(s -> player(s).getInventory().countItem(ModContent.COUNTER_ITEM));
        int client = ctx.computeOnClient(mc -> mc.player.getInventory().countItem(ModContent.COUNTER_ITEM));
        System.out.println("[STANDKAUF-TEST] " + when + ": Theken Server " + server + ", Client " + client);
        check(server == want && client == want, "Theken " + when + ": Server " + server + ", Client " + client + " (erwartet " + want + ")");
    }

    /** Vormieter des Teststands (offline). */
    private static final String OLD_OWNER = "00000000-0000-4000-8000-00000000a17e";

    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void press(ClientGameTestContext ctx, String label, boolean prefix) {
        boolean ok = ctx.computeOnClient(mc -> mc.screen != null && pressIn(mc.screen.children(), label, prefix));
        if (!ok) throw new AssertionError("Knopf nicht gefunden: " + label + (prefix ? "…" : ""));
    }

    private static boolean pressIn(List<? extends GuiEventListener> children, String label, boolean prefix) {
        for (var child : children) {
            if (child instanceof AbstractButton b && b.visible && b.active) {
                String text = b.getMessage().getString();
                if (prefix ? text.startsWith(label) : text.equals(label)) {
                    b.onPress(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0));
                    return true;
                }
            }
            if (child instanceof ContainerEventHandler c && pressIn(c.children(), label, prefix)) return true;
        }
        return false;
    }
}
