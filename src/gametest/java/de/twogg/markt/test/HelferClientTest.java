package de.twogg.markt.test;

import de.twogg.economy.api.Economy;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.compat.AtmosCompat;
import de.twogg.markt.content.BoardTopBlock;
import de.twogg.markt.content.ModContent;
import de.twogg.markt.content.PlannerItem;
import de.twogg.markt.core.Box;
import de.twogg.markt.server.Inv;
import de.twogg.markt.server.Levels;
import de.twogg.markt.server.Pay;
import de.twogg.markt.server.Selections;
import de.twogg.markt.server.Send;
import de.twogg.markt.server.SnowService;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Hilfen der Server-Seite in einer echten Welt: Dimensionen, Inventar und Lagerkisten ({@link Inv}), Buchungen über die
 * Bank ({@link Pay}, auch vorgemerkt bis zum nächsten Login), Fensterdaten ({@link Send}), Marktplaner, Brett-Aufsatz,
 * Schnee-Erkennung und TwoGG Atmos (fehlt im Test: alles still ohne Fehler).
 */
public final class HelferClientTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(ui -> ui.setAllowCommands(true)).create()) {
            sp.getClientLevel().waitForChunksRender();
            sp.getServer().runCommand("gamemode survival @a");
            sp.getServer().runCommand("event schnellstart Helfer-Test");
            ctx.waitTicks(10);
            check(sp.getServer().computeOnServer(s -> Economy.available()), "Bank läuft (Event-Schnellstart)");

            check(sp.getServer().computeOnServer(s -> Levels.of("minecraft:overworld") == s.overworld()
                    && Levels.of("minecraft:the_nether") != null && Levels.of("twogg_markt:gibtsnicht") == null
                    && Levels.of("kaputt::") == null && Levels.of(null) == null), "Levels.of");
            check(TwoggMarkt.id("job_board").toString().equals("twogg_markt:job_board"), "TwoggMarkt.id");

            check(sp.getServer().computeOnServer(s -> inventar(player(s))).equals("100/2204/30/70"), "Inventar: "
                    + sp.getServer().computeOnServer(s -> inventar(player(s))));
            check(sp.getServer().computeOnServer(HelferClientTest::kisten).equals("1/40/25/15"), "Lagerkisten: "
                    + sp.getServer().computeOnServer(HelferClientTest::kisten));
            check(sp.getServer().computeOnServer(s -> buchungen(player(s))).equals("true/25/ok/-10/ok/0/7/7/0"), "Buchungen: "
                    + sp.getServer().computeOnServer(s -> buchungen(player(s))));
            check(sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                var v = Send.base(p, "markt", null, true);
                return Send.canOpen(p) && v.screen.equals("markt") && v.message.isEmpty() && v.error && v.hasAccount
                        && v.balance == Economy.balance(p) && v.pending == 0;
            }), "Send: Mod erkannt, Grunddaten im Fenster");

            check(sp.getServer().computeOnServer(HelferClientTest::planer).equals("true/true/true"), "Marktplaner: "
                    + sp.getServer().computeOnServer(HelferClientTest::planer));
            check(sp.getServer().computeOnServer(HelferClientTest::brett).equals("false/true/air"), "Brett-Aufsatz: "
                    + sp.getServer().computeOnServer(HelferClientTest::brett));
            check(SnowService.isSnow(Blocks.SNOW.defaultBlockState()) && SnowService.isSnow(Blocks.SNOW_BLOCK.defaultBlockState())
                    && !SnowService.isSnow(Blocks.POWDER_SNOW.defaultBlockState()) && !SnowService.isSnow(Blocks.STONE.defaultBlockState()), "Schnee erkannt");
            check(sp.getServer().computeOnServer(s -> {
                ServerPlayer p = player(s);
                AtmosCompat.clear(p, 1f);
                return !AtmosCompat.loaded() && !AtmosCompat.set(p, "schnee", 1f) && AtmosCompat.presets().isEmpty();
            }), "Ohne TwoGG Atmos: nichts zu tun, keine Fehler");
        }
    }

    /** Geben (über mehrere Stapel), Platz, Entnehmen. */
    private static String inventar(ServerPlayer p) {
        p.getInventory().clearContent();
        Inv.give(p, new ItemStack(Items.APPLE, 100));
        int count = Inv.count(p, Inv.item(Items.APPLE));
        long room = Inv.room(p, new ItemStack(Items.APPLE));
        int taken = Inv.take(p, Inv.item(Items.APPLE), 30).stream().mapToInt(ItemStack::getCount).sum();
        String out = count + "/" + room + "/" + taken + "/" + Inv.count(p, Inv.item(Items.APPLE));
        p.getInventory().clearContent();
        return out;
    }

    /** Kiste im Stand finden, zählen, entnehmen (erst die erste Kiste, dann die nächste). */
    private static String kisten(MinecraftServer s) {
        ServerLevel l = s.overworld();
        BlockPos base = player(s).blockPosition().offset(3, 0, 3);
        l.setBlockAndUpdate(base, Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest = (ChestBlockEntity) l.getBlockEntity(base);
        chest.setItem(0, new ItemStack(Items.APPLE, 30));
        chest.setItem(5, new ItemStack(Items.APPLE, 10));
        chest.setItem(6, new ItemStack(Items.BREAD, 3));
        List<Container> found = Inv.storage(l, Box.of("minecraft:overworld", base.getX() - 1, base.getY(), base.getZ() - 1,
                base.getX() + 1, base.getY() + 1, base.getZ() + 1));
        int before = Inv.count(found, Inv.item(Items.APPLE));
        int taken = Inv.take(new ArrayList<>(found), Inv.item(Items.APPLE), 25).stream().mapToInt(ItemStack::getCount).sum();
        String out = found.size() + "/" + before + "/" + taken + "/" + Inv.count(found, Inv.item(Items.APPLE));
        l.setBlockAndUpdate(base, Blocks.AIR.defaultBlockState());
        return out;
    }

    /** Auszahlen, abbuchen, 0 abbuchen, vormerken und beim Login gutschreiben. */
    private static String buchungen(ServerPlayer p) {
        long b0 = Economy.balance(p);
        boolean paid = Pay.payout(p, 25, false, "test", "Helfer-Test");
        long b1 = Economy.balance(p);
        var charge = Pay.charge(p, 10, false, "test", "Helfer-Test");
        long b2 = Economy.balance(p);
        var zero = Pay.charge(p, 0, false, "test", "Helfer-Test");
        long b3 = Economy.balance(p);
        Pay.later(p.getUUID().toString(), p.getGameProfile().name(), 7, "Helfer-Test: vorgemerkt");
        long pending = Send.base(p, "markt", "", false).pending;
        Pay.settle(p);
        long b4 = Economy.balance(p);
        boolean left = MarktRuntime.data().pending.containsKey(p.getUUID().toString());
        return paid + "/" + (b1 - b0) + "/" + (charge.ok() ? "ok" : charge.message()) + "/" + (b2 - b1) + "/"
                + (zero.ok() ? "ok" : zero.message()) + "/" + (b3 - b2) + "/" + pending + "/" + (b4 - b3) + "/" + (left ? 1 : 0);
    }

    /** Rechtsklick mit dem Marktplaner setzt Ecke 2 (Admin). */
    private static String planer(MinecraftServer s) {
        ServerPlayer p = player(s);
        Selections.clear(p);
        ItemStack planner = new ItemStack(ModContent.PLANNER);
        p.setItemInHand(InteractionHand.MAIN_HAND, planner);
        BlockPos pos = p.blockPosition().below();
        var result = planner.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        var sel = Selections.get(p);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Selections.clear(p);
        return (ModContent.PLANNER instanceof PlannerItem) + "/" + result.consumesAction() + "/" + (sel != null && pos.equals(sel.b) && sel.a == null);
    }

    /** Aufsatz hält nur auf dem Brett und verschwindet mit ihm. */
    private static String brett(MinecraftServer s) {
        ServerLevel l = s.overworld();
        BlockPos pos = player(s).blockPosition().offset(-3, 0, 3);
        var top = ModContent.BOARD_TOP.defaultBlockState();
        boolean alone = top.canSurvive(l, pos.above());
        l.setBlockAndUpdate(pos, ModContent.BOARD.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        l.setBlockAndUpdate(pos.above(), top.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        boolean onBoard = ModContent.BOARD_TOP instanceof BoardTopBlock && top.canSurvive(l, pos.above());
        l.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        String after = l.getBlockState(pos.above()).isAir() ? "air" : l.getBlockState(pos.above()).toString();
        l.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        return alone + "/" + onBoard + "/" + after;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(boolean ok, String what) {
        System.out.println("[HELFER-TEST] " + (ok ? "OK     " : "FEHLER ") + what);
        if (!ok) throw new AssertionError(what);
    }
}
