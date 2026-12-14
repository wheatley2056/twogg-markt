package de.twogg.markt.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import de.twogg.markt.MarktRuntime;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Befehle für Brandt: {@code /werkstatt}, {@code /tierheim} und {@code /markt werkstatt|tierheim|zeit …}. */
final class BrandtCommands {
    private BrandtCommands() {}

    private static final SuggestionProvider<CommandSourceStack> KUNDEN =
            (ctx, b) -> SharedSuggestionProvider.suggest(WerkstattService.names(), b);

    /**
     * {@code /werkstatt} für alle (seit 0.6.1.s1): Brandts Werkstatt über Chat mit klickbaren Texten – {@code liste},
     * {@code abgeben} (Preis nennen), {@code abgeben konto|bar|marke [kennung]}, {@code abholen}.
     */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> werkstattPlayer() {
        return literal("werkstatt")
                .executes(c -> werkstattAs(c, p -> WerkstattService.menu(p, false)))
                .then(literal("liste").executes(c -> werkstattAs(c, p -> WerkstattService.menu(p, false))))
                .then(literal("abholen").executes(c -> werkstattAs(c, WerkstattService::pickup)))
                .then(literal("abgeben").executes(c -> werkstattAs(c, WerkstattService::quote))
                        .then(submit("konto", WerkstattService.Mode.KONTO))
                        .then(submit("bar", WerkstattService.Mode.BAR))
                        .then(submit("marke", WerkstattService.Mode.MARKE)));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> submit(String name, WerkstattService.Mode mode) {
        return literal(name)
                .executes(c -> werkstattAs(c, p -> WerkstattService.submit(p, mode, null)))
                .then(argument("kennung", StringArgumentType.word()).executes(c ->
                        werkstattAs(c, p -> WerkstattService.submit(p, mode, StringArgumentType.getString(c, "kennung")))));
    }

    private static int werkstattAs(CommandContext<CommandSourceStack> c, java.util.function.Consumer<ServerPlayer> action) {
        ServerPlayer p = CommandSupport.player(c);
        if (p == null || !MarktRuntime.running()) return 0;
        action.accept(p);
        return 1;
    }

    /**
     * {@code /markt werkstatt …} (OP 2, seit 0.6.1.s1): {@code oeffnen <spieler>} für den Storyteller-NPC Brandt (Aktion
     * „Befehl“ mit {@code markt werkstatt oeffnen {player}}), Verwaltung unter {@code admin}.
     */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> werkstatt() {
        return literal("werkstatt")
                .then(literal("oeffnen")
                        .executes(c -> {
                            ServerPlayer p = CommandSupport.player(c);
                            return p == null ? 0 : werkstattOpen(c, List.of(p));
                        })
                        .then(argument("spieler", EntityArgument.players()).executes(c -> werkstattOpen(c, EntityArgument.getPlayers(c, "spieler")))))
                .then(literal("admin")
                        .then(literal("liste").executes(c -> {
                            for (Component line : WerkstattService.adminList()) c.getSource().sendSuccess(() -> line, false);
                            return 1;
                        }))
                        .then(literal("fertig").then(argument("name", StringArgumentType.word()).suggests(KUNDEN).executes(c ->
                                CommandSupport.say(c, WerkstattService.adminFinish(StringArgumentType.getString(c, "name"))))))
                        .then(literal("zurueckgeben").then(argument("name", StringArgumentType.word()).suggests(KUNDEN).executes(c ->
                                CommandSupport.say(c, WerkstattService.adminReturn(StringArgumentType.getString(c, "name"))))))
                        .then(literal("marken").then(argument("name", StringArgumentType.word()).suggests(KUNDEN)
                                .then(argument("anzahl", IntegerArgumentType.integer(0, 1000)).executes(c ->
                                        CommandSupport.say(c, WerkstattService.adminTokens(StringArgumentType.getString(c, "name"),
                                                IntegerArgumentType.getInteger(c, "anzahl"))))))));
    }

    private static int werkstattOpen(CommandContext<CommandSourceStack> c, java.util.Collection<ServerPlayer> to) {
        if (!MarktRuntime.running()) return 0;
        int n = 0;
        for (ServerPlayer p : to) {
            // seit 0.7.0: Brandts Fenster auf dem Reiter „Werkstatt“; alte Clients (ohne Reiter) bekommen das Chat-Menü
            if (!WerkstattService.enabled()) { c.getSource().sendFailure(Component.literal("Brandts Werkstatt ist abgeschaltet (werkstatt.enabled).")); return 0; }
            if (!BrandtService.open(p, BrandtService.WERKSTATT)) {
                String err = WerkstattService.open(p);
                if (err != null) { c.getSource().sendFailure(Component.literal(err)); return 0; }
            }
            n++;
        }
        return n;
    }

    /**
     * {@code /markt zeit oeffnen <spieler>} (OP 2, seit 0.7.0): Brandts Fenster auf dem Reiter „Farmwelt-Zeit“ (für den
     * Storyteller-NPC: Antwort „Mehr Zeit draußen“). Alte Clients ohne Reiter bekommen das Chat-Angebot der Farmwelt
     * ({@code farmwelt zeitkaufen anbieten <spieler>}).
     */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> zeit() {
        return literal("zeit")
                .then(literal("oeffnen")
                        .executes(c -> {
                            ServerPlayer p = CommandSupport.player(c);
                            return p == null ? 0 : zeitOpen(c, List.of(p));
                        })
                        .then(argument("spieler", EntityArgument.players()).executes(c -> zeitOpen(c, EntityArgument.getPlayers(c, "spieler")))));
    }

    private static int zeitOpen(CommandContext<CommandSourceStack> c, java.util.Collection<ServerPlayer> to) {
        if (!MarktRuntime.running()) return 0;
        int n = 0;
        for (ServerPlayer p : to) {
            if (BrandtService.open(p, BrandtService.ZEIT)) {
                n++;
                continue;
            }
            if (!de.twogg.markt.compat.FarmweltCompat.loaded()) {
                c.getSource().sendFailure(Component.literal("TwoGG Farmwelt ist nicht geladen – kein Zeitkauf."));
                return 0;
            }
            var server = c.getSource().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "farmwelt zeitkaufen anbieten " + p.getGameProfile().name());
            n++;
        }
        return n;
    }

    private static final SuggestionProvider<CommandSourceStack> HALTER =
            (ctx, b) -> SharedSuggestionProvider.suggest(TierheimService.names(), b);

    private static final SuggestionProvider<CommandSourceStack> ARTEN =
            (ctx, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(de.twogg.markt.core.Tierheim.Art.values()).map(a -> a.key).toList(), b);

    private static final SuggestionProvider<CommandSourceStack> VARIANTEN = (ctx, b) -> {
        var a = de.twogg.markt.core.Tierheim.Art.of(StringArgumentType.getString(ctx, "art"));
        return SharedSuggestionProvider.suggest(a == null ? List.of() : a.varianten.stream().map(de.twogg.markt.core.Tierheim.Variante::key).toList(), b);
    };

    /**
     * {@code /tierheim} für alle (seit 0.6.1.s2): Brandts Tierheim über Chat mit klickbaren Texten – {@code liste},
     * {@code art <art>}, {@code aussehen <art> <variante>}, {@code name <schlüssel> <name>},
     * {@code kaufen <schlüssel> konto|bar}, {@code abbrechen [schlüssel]}.
     */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> tierheimPlayer() {
        return literal("tierheim")
                .executes(c -> werkstattAs(c, p -> TierheimService.menu(p, false)))
                .then(literal("liste").executes(c -> werkstattAs(c, p -> TierheimService.menu(p, false))))
                .then(literal("art").then(argument("art", StringArgumentType.word()).suggests(ARTEN).executes(c ->
                        werkstattAs(c, p -> TierheimService.choose(p, StringArgumentType.getString(c, "art"))))))
                .then(literal("aussehen").then(argument("art", StringArgumentType.word()).suggests(ARTEN)
                        .then(argument("variante", StringArgumentType.word()).suggests(VARIANTEN).executes(c ->
                                werkstattAs(c, p -> TierheimService.look(p, StringArgumentType.getString(c, "art"), StringArgumentType.getString(c, "variante")))))))
                .then(literal("name").then(argument("schluessel", StringArgumentType.word())
                        .executes(c -> werkstattAs(c, p -> TierheimService.name(p, StringArgumentType.getString(c, "schluessel"), "")))
                        .then(argument("name", StringArgumentType.greedyString()).executes(c ->
                                werkstattAs(c, p -> TierheimService.name(p, StringArgumentType.getString(c, "schluessel"), StringArgumentType.getString(c, "name")))))))
                .then(literal("kaufen").then(argument("schluessel", StringArgumentType.word())
                        .then(literal("konto").executes(c -> werkstattAs(c, p -> TierheimService.buy(p, StringArgumentType.getString(c, "schluessel"), TierheimService.Mode.KONTO))))
                        .then(literal("bar").executes(c -> werkstattAs(c, p -> TierheimService.buy(p, StringArgumentType.getString(c, "schluessel"), TierheimService.Mode.BAR))))))
                .then(literal("abbrechen").executes(c -> werkstattAs(c, p -> TierheimService.cancel(p, null)))
                        .then(argument("schluessel", StringArgumentType.word()).executes(c ->
                                werkstattAs(c, p -> TierheimService.cancel(p, StringArgumentType.getString(c, "schluessel"))))));
    }

    /**
     * {@code /markt tierheim …} (OP 2, seit 0.6.1.s2): {@code oeffnen <spieler>} für den Storyteller-NPC Brandt (Aktion
     * „Befehl“ mit {@code markt tierheim oeffnen {player}}), Verwaltung unter {@code admin}.
     */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> tierheim() {
        return literal("tierheim")
                .then(literal("oeffnen")
                        .executes(c -> {
                            ServerPlayer p = CommandSupport.player(c);
                            return p == null ? 0 : tierheimOpen(c, List.of(p));
                        })
                        .then(argument("spieler", EntityArgument.players()).executes(c -> tierheimOpen(c, EntityArgument.getPlayers(c, "spieler")))))
                .then(literal("admin")
                        .then(literal("liste")
                                .executes(c -> tierheimList(c, null))
                                .then(argument("name", StringArgumentType.word()).suggests(HALTER).executes(c -> tierheimList(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("zuruecksetzen").then(argument("name", StringArgumentType.word()).suggests(HALTER).executes(c ->
                                CommandSupport.say(c, TierheimService.adminReset(StringArgumentType.getString(c, "name"))))))
                        .then(literal("entfernen").then(argument("name", StringArgumentType.word()).suggests(HALTER)
                                .then(argument("tier", StringArgumentType.greedyString()).executes(c ->
                                        CommandSupport.say(c, TierheimService.adminRemove(StringArgumentType.getString(c, "name"), StringArgumentType.getString(c, "tier"))))))));
    }

    private static int tierheimList(CommandContext<CommandSourceStack> c, String name) {
        if (!MarktRuntime.running()) return 0;
        for (Component line : TierheimService.adminList(name)) c.getSource().sendSuccess(() -> line, false);
        return 1;
    }

    private static int tierheimOpen(CommandContext<CommandSourceStack> c, java.util.Collection<ServerPlayer> to) {
        if (!MarktRuntime.running()) return 0;
        int n = 0;
        for (ServerPlayer p : to) {
            // seit 0.7.0: Brandts Fenster auf dem Reiter „Tierheim“; alte Clients (ohne Reiter) bekommen das Chat-Menü
            if (!TierheimService.enabled()) { c.getSource().sendFailure(Component.literal("Brandts Tierheim ist abgeschaltet (tierheim.enabled).")); return 0; }
            if (!BrandtService.open(p, BrandtService.TIERHEIM)) {
                String err = TierheimService.open(p);
                if (err != null) { c.getSource().sendFailure(Component.literal(err)); return 0; }
            }
            n++;
        }
        return n;
    }
}
