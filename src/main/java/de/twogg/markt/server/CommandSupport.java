package de.twogg.markt.server;

import com.mojang.brigadier.context.CommandContext;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.net.Views;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static net.minecraft.commands.Commands.literal;

/** Gemeinsame Hilfen der Befehle: Spieler aus dem Befehl, Admin-Aktion ausführen, Antwort im Chat. */
final class CommandSupport {
    private CommandSupport() {}

    static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    /**
     * Antwort auf einen Verwaltungsbefehl, der etwas ändert: wie {@link #say}, dazu eine Zeile im Server-Log mit dem
     * Ausführenden (ohne Meldung an andere Ops).
     */
    static int sayAdmin(CommandContext<CommandSourceStack> c, String msg) {
        TwoggMarkt.LOGGER.info("Marktleitung {}: {}", c.getSource().getTextName(), msg);
        return say(c, msg);
    }

    static ServerPlayer player(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) c.getSource().sendFailure(Component.literal("Nur im Spiel."));
        return p;
    }

    static int admin(CommandContext<CommandSourceStack> c, Views.Action a) {
        ServerPlayer p = player(c);
        if (p == null || !MarktRuntime.running()) return 0;
        try {
            String msg = AdminService.run(p, a);
            MarktRuntime.markDirty();
            if (!msg.isEmpty()) c.getSource().sendSuccess(() -> Component.literal(msg), true);
            StallService.refreshOpen();
            return 1;
        } catch (IllegalArgumentException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }
}
