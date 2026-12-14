package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.Box;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktEvent;
import de.twogg.markt.core.Plot;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

import java.util.ArrayList;
import java.util.List;

/** Finale des Weihnachtsmarkts: Losbude, Wichteln, Wettbewerbe, Feuerwerk. */
final class EventFinale {
    private EventFinale() {}

    static List<String> lottery() {
        MarktEvent e = EventService.ev();
        List<String> out = new ArrayList<>();
        if (!EventService.cfg().lottery || e.tickets.isEmpty()) return out;
        long payout = MarketMath.percent(e.pot, EventService.cfg().potPayoutPercent);
        List<Double> shares = EventService.cfg().lotteryShares;
        List<String> winners = MarketMath.drawLottery(e.tickets, shares.size(), EventService.RND);
        out.add("Losbude (" + e.tickets.values().stream().mapToInt(Integer::intValue).sum() + " Lose, Topf " + MarktRuntime.fmt(e.pot) + "):");
        for (int i = 0; i < winners.size(); i++) {
            long prize = MarketMath.percent(payout, shares.get(i));
            String w = winners.get(i);
            EventService.payTo(w, prize, "Losbude: Platz " + (i + 1));
            out.add("  " + (i + 1) + ". " + EventService.name(w) + " gewinnt " + MarktRuntime.fmt(prize));
        }
        e.pot = 0;
        return out;
    }

    static List<String> wichteln() {
        MarktEvent e = EventService.ev();
        List<String> out = new ArrayList<>();
        if (!EventService.cfg().wichteln || e.wichtel.isEmpty()) return out;
        int[] to = MarketMath.wichtel(e.wichtel.size(), EventService.RND);
        for (int i = 0; i < to.length; i++) {
            MarktEvent.Gift g = e.wichtel.get(i);
            MarktEvent.Gift receiver = e.wichtel.get(to[i]);
            MarktRuntime.data().pickup.computeIfAbsent(receiver.from, k -> new ArrayList<>()).add(g.item);
            ServerPlayer p = EventService.online(receiver.from);
            if (p != null) {
                p.sendSystemMessage(Component.literal("🎁 Dein Wichtelgeschenk ist da! Abholen an der Losbude oder am Auftragsbrett (Abholfach).")
                        .withStyle(ChatFormatting.GREEN));
            }
        }
        out.add("Wichteln: " + e.wichtel.size() + " Geschenke verteilt – abholen im Abholfach.");
        e.wichtel.clear();
        return out;
    }

    static List<String> contest() {
        List<String> out = new ArrayList<>();
        List<Double> prizes = EventService.cfg().prizes;
        long now = MarktRuntime.now();
        if (EventService.cfg().vote) {
            var top = MarketMath.top(EventService.voteValues(), Math.max(1, prizes.size()));
            if (!top.isEmpty()) out.add("Schönster Stand:");
            for (int i = 0; i < top.size(); i++) {
                Plot p = MarktRuntime.data().plots.get(top.get(i).getKey());
                long prize = i < prizes.size() ? MarketMath.tenths(prizes.get(i)) : 0;
                String owner = p.active(now) ? p.owner : "";
                if (!owner.isEmpty() && prize > 0) EventService.payTo(owner, prize, "Schönster Stand: Platz " + (i + 1));
                out.add("  " + (i + 1) + ". " + p.name + (owner.isEmpty() ? "" : " (" + p.ownerName + ")") + " – " + top.get(i).getValue() + (top.get(i).getValue() == 1 ? " Stimme" : " Stimmen")
                        + (prize > 0 && !owner.isEmpty() ? ", " + MarktRuntime.fmt(prize) : ""));
            }
        }
        for (EventService.Category c : EventService.CATEGORIES) {
            var top = MarketMath.top(EventService.values(c), Math.max(1, prizes.size()));
            if (top.isEmpty()) continue;
            out.add(c.title() + ":");
            for (int i = 0; i < top.size(); i++) {
                long prize = i < prizes.size() ? MarketMath.tenths(prizes.get(i)) : 0;
                String who = top.get(i).getKey();
                if (prize > 0) EventService.payTo(who, prize, c.title() + ": Platz " + (i + 1));
                out.add("  " + (i + 1) + ". " + EventService.name(who) + " – " + c.fmt().apply(top.get(i).getValue()) + (prize > 0 ? ", " + MarktRuntime.fmt(prize) : ""));
            }
        }
        return out;
    }

    static void fireworks() {
        if (!EventService.cfg().fireworks) return;
        List<double[]> spots = new ArrayList<>();
        var top = MarketMath.top(EventService.voteValues(), 1);
        Box area = MarktRuntime.data().area;
        String dim = area != null ? area.dim : "minecraft:overworld";
        if (!top.isEmpty()) {
            Plot p = MarktRuntime.data().plots.get(top.getFirst().getKey());
            dim = p.box.dim;
            spots.add(new double[]{p.box.centerX(), p.box.maxY + 2, p.box.centerZ()});
        }
        if (area != null) {
            for (int i = 0; i < 4; i++) spots.add(new double[]{area.minX + EventService.RND.nextInt(Math.max(1, area.sizeX())), area.maxY + 1, area.minZ + EventService.RND.nextInt(Math.max(1, area.sizeZ()))});
        } else {
            for (ServerPlayer p : MarktRuntime.server().getPlayerList().getPlayers()) spots.add(new double[]{p.getX(), p.getY() + 3, p.getZ()});
        }
        ServerLevel level = Levels.of(dim);
        if (level == null) return;
        int[][] colors = {{0xE5484D, 0xFFFFFF}, {0xF2B13A, 0xFFE9A8}, {0x55E07A, 0xE5484D}};
        for (double[] s : spots) {
            int[] col = colors[EventService.RND.nextInt(colors.length)];
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + EventService.RND.nextInt(2), List.of(new FireworkExplosion(
                    EventService.RND.nextBoolean() ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL,
                    IntList.of(col), IntList.of(0xFFFFFF), true, true))));
            level.addFreshEntity(new FireworkRocketEntity(level, s[0], s[1], s[2], rocket));
        }
    }
}
