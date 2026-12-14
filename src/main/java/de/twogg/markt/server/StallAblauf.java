package de.twogg.markt.server;

import com.google.gson.JsonElement;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.Plot;
import de.twogg.markt.data.Stacks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ablauf der Stände: Übernahme durch den Markt, Rückgabe, Warnungen vor Ablauf und beim Login (aus {@link StallService}). */
public final class StallAblauf {
    private StallAblauf() {}

    /**
     * Freien Stand für einen neuen Mieter/Käufer vorbereiten (seit 0.7.0.s1). Hat ihn noch ein alter Besitzer (Miete
     * abgelaufen, der Ablauf-Takt kam noch nicht), läuft er über {@link #release}: Kasse an den alten Besitzer (online
     * sofort, sonst beim Login). Eine Kasse ohne Besitzer erbt der Neue nie – sie wird geleert und geloggt.
     */
    static void takeOver(Plot plot, String why) {
        if (plot.hasOwner()) release(plot, why);
        if (plot.till > 0) {
            TwoggMarkt.LOGGER.warn("Stand {}: Kasse ohne Besitzer ({}) vor der Neuvergabe geleert", plot.id, MarktRuntime.fmt(plot.till));
            plot.till = 0;
        }
        plot.release();
    }

    /**
     * Stand wird frei: Kasse an den Besitzer (online sofort, sonst beim nächsten Login), Ware aus den Kisten in sein
     * Abholfach (seit 0.7.1.s1), auf Wunsch zurücksetzen.
     */
    public static void release(Plot plot, String why) {
        MinecraftServer server = MarktRuntime.server();
        String owner = plot.owner, name = plot.ownerName;
        ServerPlayer op = owner.isEmpty() || server == null ? null : server.getPlayerList().getPlayer(UUID.fromString(owner));
        if (plot.till > 0 && !owner.isEmpty()) {
            if (op != null) Pay.payout(op, plot.till, false, "markt:kasse", "Standkasse " + plot.name);
            else Pay.later(owner, name, plot.till, "Standkasse " + plot.name);
            plot.till = 0;
        }
        int goods = stashGoods(plot);
        if (op != null) {
            op.sendSystemMessage(Component.literal("Dein Stand „" + plot.name + "“ ist " + why + "."
                    + (goods > 0 ? " Die Ware aus den Kisten (" + goods + " Stück) liegt in deinem Abholfach am Auftragsbrett." : ""))
                    .withStyle(ChatFormatting.GOLD));
        }
        TwoggMarkt.LOGGER.info("Stand {} ({}) {}", plot.id, name, why);
        plot.release();
        if (MarktRuntime.config().stalls.resetOnRelease && Snapshots.exists(plot.id)) Snapshots.restore(plot);
        MarktRuntime.markDirty();
    }

    /**
     * Ware aus allen Behältern des Stands (Truhen, Fässer, Shulkerkisten, Öfen, Trichter …) ins Abholfach des Besitzers
     * (seit 0.7.1.s1; vorher blieb sie in den Kisten und gehörte dem Nachmieter). Lädt die Chunks des Stands bei Bedarf.
     * Abholen am Auftragsbrett oder an der Losbude.
     *
     * @return Stückzahl
     */
    static int stashGoods(Plot plot) {
        if (!plot.hasOwner()) return 0;
        ServerLevel level = Snapshots.level(plot.box);
        if (level == null) return 0;
        var reg = level.registryAccess();
        List<JsonElement> box = null;
        int n = 0;
        for (Container c : Inv.containers(level, plot.box)) {
            boolean changed = false;
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (s.isEmpty()) continue;
                JsonElement e = Stacks.toJson(reg, s);
                if (e == null) continue;   // nicht speicherbar: bleibt liegen
                if (box == null) box = MarktRuntime.data().pickup.computeIfAbsent(plot.owner, k -> new ArrayList<>());
                box.add(e);
                n += s.getCount();
                c.setItem(i, ItemStack.EMPTY);
                changed = true;
            }
            if (changed) c.setChanged();
        }
        if (n > 0) {
            // Ware ist aus der Welt genommen: Abholfach sofort speichern
            MarktRuntime.saveSoon();
            TwoggMarkt.LOGGER.info("Stand {}: {} Stück aus den Kisten ins Abholfach von {}", plot.id, n, plot.ownerName);
        }
        return n;
    }

    /** Warnstufe vor Ablauf: 2 bei höchstens zehn Minuten, 1 bei höchstens einer Stunde, sonst 0. */
    static int stage(long left) {
        return left <= 10 * MarketMath.MINUTE ? 2 : left <= 60 * MarketMath.MINUTE ? 1 : 0;
    }

    /** Seit 0.7.1.s1 erst als gewarnt gemerkt, wenn der Mieter online ist und die Nachricht bekommt. */
    static void warn(Plot plot, ServerPlayer op, long left, int stage) {
        if (op == null) return;
        plot.warned = stage;
        MarktRuntime.markDirty();
        op.sendSystemMessage(Component.literal("Die Miete für „" + plot.name + "“ läuft in " + MarketMath.duration(left)
                + " ab. Mit /markt verlängern.").withStyle(ChatFormatting.GOLD));
    }

    /** Login (seit 0.7.1.s1): Warnungen, die offline nicht ankamen, gleich nachholen. */
    public static void join(ServerPlayer p) {
        long now = MarktRuntime.now();
        String me = p.getUUID().toString();
        for (Plot plot : MarktRuntime.data().plots.values()) {
            if (plot.bought || !me.equals(plot.owner)) continue;
            long left = plot.rentedUntil - now;
            if (left <= 0) continue;
            int stage = stage(left);
            if (stage > plot.warned) warn(plot, p, left, stage);
        }
    }

    public static void checkExpiry() {
        long now = MarktRuntime.now();
        MinecraftServer server = MarktRuntime.server();
        boolean changed = false;
        for (Plot plot : List.copyOf(MarktRuntime.data().plots.values())) {
            if (!plot.hasOwner() || plot.bought) continue;
            long left = plot.rentedUntil - now;
            if (left <= 0) {
                release(plot, "abgelaufen und wieder frei");
                changed = true;
                continue;
            }
            int stage = stage(left);
            if (stage > plot.warned) warn(plot, server.getPlayerList().getPlayer(UUID.fromString(plot.owner)), left, stage);
        }
        if (changed) StallService.refreshOpen();
    }
}
