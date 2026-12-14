package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.compat.AtmosCompat;
import de.twogg.markt.core.Box;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.MarktEvent;
import de.twogg.markt.core.Plot;
import de.twogg.markt.core.Schedule;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.net.Views;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Anzeige des Weihnachtsmarkt-Events: Fensterdaten, Bestenlisten, Tafel-Text. */
final class EventAnzeige {
    private EventAnzeige() {}

    public static Views.EventInfo info(ServerPlayer p, boolean admin) {
        MarktEvent e = EventService.ev();
        MarktConfig.Event c = EventService.cfg();
        long now = MarktRuntime.now();
        Views.EventInfo i = new Views.EventInfo();
        i.phase = e.phase.name();
        i.round = e.round;
        i.status = switch (e.phase) {
            case CLOSED -> "geschlossen";
            case OPENING -> "Eröffnung!";
            case OPEN -> "geöffnet – noch " + MarketMath.duration(e.endsAt - now);
            case FINALE -> "Siegerehrung";
        };
        i.remaining = e.running() ? Math.max(0, e.endsAt - now) : 0;
        i.total = Math.max(1, e.endsAt - e.startedAt);
        for (String s : c.schedule) i.schedule.add(Schedule.pretty(s));
        Schedule.Window next = new Schedule(c.schedule).next(LocalDateTime.now());
        i.next = next == null ? "" : EventService.DAY.format(next.start());
        i.lottery = c.lottery;
        i.wichteln = c.wichteln;
        i.vote = c.vote;
        i.advent = c.advent;
        String me = p.getUUID().toString();
        i.myTickets = e.tickets.getOrDefault(me, 0);
        i.maxTickets = c.maxTickets;
        i.ticketsTotal = e.tickets.values().stream().mapToInt(Integer::intValue).sum();
        i.players = e.tickets.size();
        i.ticketPrice = EventService.ticketPrice();
        i.pot = e.pot;
        i.potPayout = MarketMath.percent(e.pot, c.potPayoutPercent);
        String vote = e.votes.get(me);
        Plot vp = vote == null ? null : MarktRuntime.data().plots.get(vote);
        i.myVote = vp == null ? "" : vp.name;
        for (MarktEvent.Gift g : e.wichtel) {
            if (g.from.equals(me)) i.wichtelGift = Stacks.fromJson(p.level().registryAccess(), g.item).getHoverName().getString();
        }
        i.wichtelCount = e.wichtel.size();
        i.boards = boards(5);
        i.lastResults = new ArrayList<>(e.lastResults);
        i.giftReward = MarketMath.tenths(c.giftReward);
        Box area = MarktRuntime.data().area;
        i.area = area == null ? "" : area.size() + " · " + area;
        Box lb = MarktRuntime.data().leaderboard;
        i.leaderboard = lb == null ? "" : lb.minX + " " + lb.minY + " " + lb.minZ;
        if (admin) {
            i.atmosPreset = c.atmosPreset;
            i.atmosLoaded = AtmosCompat.loaded();
            i.music = c.music;
            i.bossbar = c.bossbar;
            i.onlyDuringEvent = c.onlyDuringEvent;
            i.weatherSnow = c.weatherSnow;
            i.fireworks = c.fireworks;
            i.defaultMinutes = c.defaultMinutes;
        }
        return i;
    }

    static List<Views.Board> boards(int n) {
        List<Views.Board> out = new ArrayList<>();
        if (EventService.cfg().vote) {
            Views.Board b = new Views.Board();
            b.title = "Schönster Stand";
            int k = 1;
            for (var t : MarketMath.top(EventService.voteValues(), n)) {
                Plot p = MarktRuntime.data().plots.get(t.getKey());
                b.lines.add(k++ + ". " + p.name + " – " + t.getValue() + " ★");
            }
            out.add(b);
        }
        for (EventService.Category c : EventService.CATEGORIES) {
            Views.Board b = new Views.Board();
            b.title = c.title();
            int k = 1;
            for (var t : MarketMath.top(EventService.values(c), n)) b.lines.add(k++ + ". " + EventService.name(t.getKey()) + " – " + c.fmt().apply(t.getValue()));
            out.add(b);
        }
        return out;
    }

    /** Text der Bestenliste-Tafel; wechselt alle 10 Sekunden die Kategorie. */
    static Component leaderboardText() {
        List<Views.Board> boards = boards(5);
        MutableComponent t = Component.literal("⭐ Bestenliste · " + MarktRuntime.config().title).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        if (EventService.ev().phase == MarktEvent.Phase.CLOSED) {
            t.append(Holograms.line(EventService.ev().lastResults.isEmpty() ? "Noch kein Event gelaufen" : "Letztes Event:", ChatFormatting.GRAY));
            for (int i = 1; i < EventService.ev().lastResults.size() && i < 9; i++) t.append(Holograms.line(EventService.ev().lastResults.get(i).trim(), ChatFormatting.WHITE));
            return t;
        }
        Views.Board b = boards.get((int) ((System.currentTimeMillis() / 10_000) % boards.size()));
        t.append(Holograms.line(b.title, ChatFormatting.YELLOW));
        if (b.lines.isEmpty()) t.append(Holograms.line("noch niemand", ChatFormatting.GRAY));
        for (String l : b.lines) t.append(Holograms.line(l, ChatFormatting.WHITE));
        return t;
    }
}
