package de.twogg.markt.server;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.Laden;
import de.twogg.markt.core.StockMath;
import de.twogg.markt.data.Stacks;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Befehle {@code /markt laden …} (Server-Läden) und {@code /markt lager …} (Brandts Lager). */
final class LadenCommands {
    private LadenCommands() {}

    private static final SuggestionProvider<CommandSourceStack> LAEDEN =
            (ctx, b) -> SharedSuggestionProvider.suggest(MarktRuntime.data().laeden.keySet(), b);

    private static Laden ladenArg(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "laden");
        Laden l = MarktRuntime.data().laeden.get(id);
        if (l == null) c.getSource().sendFailure(Component.literal("Unbekannter Laden: " + id + " (/markt laden liste)"));
        return l;
    }

    /**
     * {@code /markt laden …}: Server-Läden mit festen Preisen für NPCs (z. B. Storyteller: Aktion
     * „Befehl“ mit {@code markt laden oeffnen <id> {player}}).
     */
    static LiteralArgumentBuilder<CommandSourceStack> laden() {
        var root = literal("laden");
        ladenAnlegen(root);
        ladenSortiment(root);
        ladenBetrieb(root);
        return root;
    }

    /** {@code /markt laden}: Liste, neu anlegen, Info. */
    private static void ladenAnlegen(LiteralArgumentBuilder<CommandSourceStack> root) {
        var id = argument("laden", StringArgumentType.word()).suggests(LAEDEN);
        root.then(literal("liste").executes(c -> {
                    if (MarktRuntime.data().laeden.isEmpty()) return CommandSupport.say(c, "Keine Läden. Anlegen: /markt laden neu <id> <name>");
                    for (var l : MarktRuntime.data().laeden.values()) {
                        CommandSupport.say(c, l.id + " – " + l.name + (l.open ? "" : " (geschlossen)") + " · " + l.sells.size() + " Verkauf, " + l.buys.size() + " Ankauf, "
                                + l.waren.size() + " Waren mit Lager" + (LagerService.isLager(l) ? " (Brandts Lager, aus der Config)" : ""));
                    }
                    return 1;
                }))
                .then(literal("neu").then(argument("laden", StringArgumentType.word())
                        .then(argument("name", StringArgumentType.greedyString()).executes(c -> {
                            String err = LadenVerwaltung.create(StringArgumentType.getString(c, "laden"), StringArgumentType.getString(c, "name"));
                            if (err != null) { c.getSource().sendFailure(Component.literal(err)); return 0; }
                            return CommandSupport.sayAdmin(c, "Laden angelegt. Ware in die Hand: /markt laden verkauf|ankauf "
                                    + StringArgumentType.getString(c, "laden") + " <preis> [stück]");
                        }))))
                .then(literal("info").then(id.executes(c -> {
                    var l = ladenArg(c);
                    if (l == null) return 0;
                    CommandSupport.say(c, l.id + " – " + l.name + (l.subtitle.isEmpty() ? "" : " · " + l.subtitle) + (l.open ? "" : " (geschlossen)"));
                    for (var o : l.sells) CommandSupport.say(c, " " + o.id + " Verkauf: " + o.count + "× " + o.name + " für " + MarktRuntime.fmt(o.price) + " · " + o.sold + "× verkauft");
                    for (var w : l.waren) CommandSupport.say(c, " " + w.id + " Ware: " + w.name + " · " + w.unit + " Stück, Grundpreis " + MarktRuntime.fmt(w.base)
                            + " · Bestand " + w.stock + "/" + w.capacity + " (Soll " + w.target + ") · jetzt " + MarktRuntime.fmt(
                            StockMath.nextSellPrice(w.base, w.stock, w.target, w.capacity, w.unit)) + " / Ankauf "
                            + (!l.buysBack(w) ? "keiner" : MarktRuntime.fmt(StockMath.nextBuyPrice(w.base, w.stock, w.target,
                            w.capacity, l.spreadOf(w), w.unit)) + (w.spread >= 0 ? " (× " + w.spread + ")" : "") + " bis " + l.buyLimit(w)));
                    if (!l.waren.isEmpty()) CommandSupport.say(c, " Lieferung jede Woche " + l.deliveryDay + " " + l.deliveryTime + " · Ankauf = Preis × " + l.spread
                            + (l.buybackToTarget ? ", nur bis zum Soll" : ", bis zum Lagerplatz"));
                    for (var b : l.buys) CommandSupport.say(c, " " + b.id + " Ankauf: " + b.count + "× " + b.name + " für " + MarktRuntime.fmt(b.price)
                            + (b.dailyLimit > 0 ? " · " + b.dailyLimit + "/Tag" : "") + " · " + b.bought + "× angekauft");
                    return 1;
                })));
    }

    /** {@code /markt laden}: Verkauf, Ankauf, Ware mit Lager, Import. */
    private static void ladenSortiment(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("verkauf").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("preis", DoubleArgumentType.doubleArg(0.1, 1_000_000))
                                .executes(c -> sellCmd(c, 1))
                                .then(argument("stueck", IntegerArgumentType.integer(1, 576)).executes(c -> sellCmd(c, IntegerArgumentType.getInteger(c, "stueck")))
                                        .then(argument("item", StringArgumentType.greedyString()).executes(c -> sellItemCmd(c)))))))
                .then(literal("ankauf").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("preis", DoubleArgumentType.doubleArg(0.1, 1_000_000))
                                .executes(c -> buyCmd(c, 1, 0))
                                .then(argument("stueck", IntegerArgumentType.integer(1, 576))
                                        .executes(c -> buyCmd(c, IntegerArgumentType.getInteger(c, "stueck"), 0))
                                        .then(argument("tageslimit", IntegerArgumentType.integer(0, 10000))
                                                .executes(c -> buyCmd(c, IntegerArgumentType.getInteger(c, "stueck"), IntegerArgumentType.getInteger(c, "tageslimit")))
                                                .then(argument("item", StringArgumentType.greedyString()).executes(c -> buyItemCmd(c))))))))
                .then(literal("ware").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("preis", DoubleArgumentType.doubleArg(0.1, 1_000_000))
                        .then(argument("einheit", IntegerArgumentType.integer(1, 576))
                        .then(argument("lager", IntegerArgumentType.integer(1, 1_000_000))
                        .then(argument("soll", IntegerArgumentType.integer(0, 1_000_000)).executes(c -> {
                            ServerPlayer p = CommandSupport.player(c);
                            var l = ladenArg(c);
                            if (p == null || l == null) return 0;
                            return CommandSupport.sayAdmin(c, LadenVerwaltung.putWare(p.level().registryAccess(), l, p.getMainHandItem(), null,
                                    DoubleArgumentType.getDouble(c, "preis"), IntegerArgumentType.getInteger(c, "einheit"),
                                    IntegerArgumentType.getInteger(c, "lager"), IntegerArgumentType.getInteger(c, "soll")));
                        })))))))
                .then(literal("import").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("datei", StringArgumentType.word()).executes(c -> {
                            var l = ladenArg(c);
                            if (l == null) return 0;
                            for (String line : LadenVerwaltung.importFile(c.getSource().registryAccess(), l, StringArgumentType.getString(c, "datei"))) CommandSupport.sayAdmin(c, line);
                            return 1;
                        }))));
    }

    /** {@code /markt laden}: Lieferung, Bestand, Zeilen, Öffnen und Schließen. */
    private static void ladenBetrieb(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("lieferung").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN).executes(c -> {
                    var l = ladenArg(c);
                    if (l == null) return 0;
                    LadenService.deliver(l);
                    return CommandSupport.sayAdmin(c, "Lieferung für " + l.name + ": alle Waren bis zum Soll aufgefüllt" + (l.trimSurplus ? ", Überschuss zurück." : " (Überschuss bleibt)."));
                })))
                .then(literal("lieferzeit").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("tag", StringArgumentType.word()).suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"), b))
                        .then(argument("zeit", StringArgumentType.string()).executes(c -> {
                            var l = ladenArg(c);
                            if (l == null) return 0;
                            l.deliveryDay = StringArgumentType.getString(c, "tag").toUpperCase(Locale.ROOT);
                            l.deliveryTime = StringArgumentType.getString(c, "zeit");
                            MarktRuntime.markDirty();
                            return CommandSupport.sayAdmin(c, "Lieferung jede Woche " + l.deliveryDay + " " + l.deliveryTime + " (" + l.zone + ").");
                        })))))
                .then(literal("bestand").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("zeile", StringArgumentType.word())
                        .then(argument("stueck", IntegerArgumentType.integer(0, 1_000_000)).executes(c -> {
                            var l = ladenArg(c);
                            if (l == null) return 0;
                            var w = l.ware(StringArgumentType.getString(c, "zeile"));
                            if (w == null) { c.getSource().sendFailure(Component.literal("Keine Ware mit dieser ID.")); return 0; }
                            w.stock = Math.min(w.capacity, IntegerArgumentType.getInteger(c, "stueck"));
                            MarktRuntime.markDirty();
                            return CommandSupport.sayAdmin(c, w.name + ": Bestand " + w.stock + "/" + w.capacity + ".");
                        })))))
                .then(literal("entfernen").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("zeile", StringArgumentType.word()).executes(c -> {
                            var l = ladenArg(c);
                            if (l == null) return 0;
                            String z = StringArgumentType.getString(c, "zeile");
                            if (!LadenVerwaltung.remove(l, z)) { c.getSource().sendFailure(Component.literal("Keine Zeile " + z + " (/markt laden info " + l.id + ")")); return 0; }
                            return CommandSupport.sayAdmin(c, "Zeile " + z + " entfernt.");
                        }))))
                .then(literal("untertitel").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .then(argument("text", StringArgumentType.greedyString()).executes(c -> {
                            var l = ladenArg(c);
                            if (l == null) return 0;
                            l.subtitle = StringArgumentType.getString(c, "text");
                            MarktRuntime.markDirty();
                            return CommandSupport.sayAdmin(c, "Untertitel gesetzt.");
                        }))))
                .then(literal("auf").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN).executes(c -> openState(c, true))))
                .then(literal("zu").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN).executes(c -> openState(c, false))))
                .then(literal("loeschen").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN).executes(c -> {
                    var l = ladenArg(c);
                    if (l == null) return 0;
                    MarktRuntime.data().laeden.remove(l.id);
                    MarktRuntime.markDirty();
                    return CommandSupport.sayAdmin(c, "Laden " + l.id + " gelöscht.");
                })))
                .then(literal("oeffnen").then(argument("laden", StringArgumentType.word()).suggests(LAEDEN)
                        .executes(c -> {
                            ServerPlayer p = CommandSupport.player(c);
                            return p == null ? 0 : openFor(c, List.of(p));
                        })
                        .then(argument("spieler", EntityArgument.players()).executes(c -> openFor(c, EntityArgument.getPlayers(c, "spieler"))))));
    }

    /** {@code /markt lager}: Brandts Lager – Stand des Abgleichs, Abgleich, Nachschub sofort. */
    static LiteralArgumentBuilder<CommandSourceStack> lager() {
        return literal("lager")
                .executes(LadenCommands::lagerInfo)
                .then(literal("abgleich").executes(c -> {
                    LagerService.sync();
                    TwoggMarkt.LOGGER.info("Marktleitung {}: Brandts Lager abgeglichen", c.getSource().getTextName());
                    return lagerInfo(c);
                }))
                .then(literal("nachschub").executes(c -> {
                    var cfg = MarktRuntime.config().lager;
                    var l = cfg == null ? null : MarktRuntime.data().laeden.get(cfg.laden);
                    if (l == null || !LagerService.isLager(l)) {
                        c.getSource().sendFailure(Component.literal("Brandts Lager ist nicht eingerichtet (lager.enabled, lager.laden)."));
                        return 0;
                    }
                    LadenService.deliver(l);
                    TwoggMarkt.LOGGER.info("Marktleitung {}: Nachschub für {}", c.getSource().getTextName(), l.name);
                    c.getSource().sendSuccess(() -> Component.literal("Nachschub für " + l.name + ": alle Waren bis zum Wochenbestand aufgefüllt."), true);
                    return 1;
                }));
    }

    private static int lagerInfo(CommandContext<CommandSourceStack> c) {
        List<String> r = LagerService.report();
        if (r.isEmpty()) return CommandSupport.say(c, "Brandts Lager: noch kein Abgleich (/markt lager abgleich).");
        CommandSupport.say(c, "Brandts Lager: " + r.getFirst());
        for (String line : r.subList(1, r.size())) c.getSource().sendSuccess(() -> Component.literal(" " + line).withStyle(ChatFormatting.GOLD), false);
        var cfg = MarktRuntime.config().lager;
        if (cfg != null) CommandSupport.say(c, " Waren und Preise: /markt laden info " + cfg.laden);
        return 1;
    }

    private static int sellCmd(CommandContext<CommandSourceStack> c, int count) {
        ServerPlayer p = CommandSupport.player(c);
        var l = ladenArg(c);
        if (p == null || l == null) return 0;
        return CommandSupport.sayAdmin(c, LadenVerwaltung.addSell(p, l, DoubleArgumentType.getDouble(c, "preis"), count));
    }

    private static ItemStack itemArg(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "item").trim();
        var item = Stacks.item(id.contains(":") ? id : "minecraft:" + id);
        if (item == null) {
            c.getSource().sendFailure(Component.literal("Unbekanntes Item: " + id));
            return ItemStack.EMPTY;
        }
        return new ItemStack(item);
    }

    private static int sellItemCmd(CommandContext<CommandSourceStack> c) {
        var l = ladenArg(c);
        ItemStack st = itemArg(c);
        if (l == null || st.isEmpty()) return 0;
        return CommandSupport.sayAdmin(c, LadenVerwaltung.addSell(c.getSource().registryAccess(), st, l, DoubleArgumentType.getDouble(c, "preis"),
                IntegerArgumentType.getInteger(c, "stueck")));
    }

    private static int buyItemCmd(CommandContext<CommandSourceStack> c) {
        var l = ladenArg(c);
        ItemStack st = itemArg(c);
        if (l == null || st.isEmpty()) return 0;
        return CommandSupport.sayAdmin(c, LadenVerwaltung.addBuy(c.getSource().registryAccess(), st, l, DoubleArgumentType.getDouble(c, "preis"),
                IntegerArgumentType.getInteger(c, "stueck"), IntegerArgumentType.getInteger(c, "tageslimit")));
    }

    private static int buyCmd(CommandContext<CommandSourceStack> c, int count, int limit) {
        ServerPlayer p = CommandSupport.player(c);
        var l = ladenArg(c);
        if (p == null || l == null) return 0;
        return CommandSupport.sayAdmin(c, LadenVerwaltung.addBuy(p, l, DoubleArgumentType.getDouble(c, "preis"), count, limit));
    }

    private static int openState(CommandContext<CommandSourceStack> c, boolean open) {
        var l = ladenArg(c);
        if (l == null) return 0;
        l.open = open;
        MarktRuntime.markDirty();
        return CommandSupport.sayAdmin(c, l.name + (open ? " ist geöffnet." : " ist geschlossen."));
    }

    private static int openFor(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> to) {
        String id = StringArgumentType.getString(c, "laden");
        int n = 0;
        for (ServerPlayer p : to) {
            String err = LadenService.open(p, id);
            if (err != null) { c.getSource().sendFailure(Component.literal(err)); return 0; }
            n++;
        }
        return n;
    }
}
