package de.twogg.markt.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import de.twogg.markt.net.Views;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Befehlsbaum von {@link MarktCommands}, {@link LadenCommands} und {@link BrandtCommands}: Spielerbefehle ohne Rechte,
 * Verwaltung nur für Spielleiter (Stufe 2), Unterbefehle vollständig, von der Konsole eine klare Absage ({@link CommandSupport}). Die Befehle selbst prüfen die Client-Tests.
 */
class CommandTreeTest {
    private static CommandDispatcher<CommandSourceStack> dispatcher;

    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        dispatcher = new CommandDispatcher<>();
        MarktCommands.register(dispatcher);
    }

    private static CommandSourceStack source(PermissionSet perms) {
        return source(CommandSource.NULL, perms);
    }

    private static CommandSourceStack source(CommandSource out, PermissionSet perms) {
        return new CommandSourceStack(out, Vec3.ZERO, Vec2.ZERO, null, perms, "test", Component.literal("test"), null, null);
    }

    /** Konsole: nimmt Erfolgs- und Fehlermeldungen an und merkt sie sich. */
    private static CommandSource console(List<String> out) {
        return new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                out.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
    }

    private static CommandNode<CommandSourceStack> node(String... path) {
        CommandNode<CommandSourceStack> n = dispatcher.getRoot();
        for (String p : path) {
            n = n.getChild(p);
            assertNotNull(n, "fehlt: /" + String.join(" ", path));
        }
        return n;
    }

    private static List<String> children(CommandNode<CommandSourceStack> n) {
        return n.getChildren().stream().map(CommandNode::getName).toList();
    }

    @Test
    void spielerbefehleOhneRechte() {
        CommandSourceStack spieler = source(PermissionSet.NO_PERMISSIONS);
        assertEquals(List.of("werkstatt", "tierheim", "markt"), children(dispatcher.getRoot()));
        for (String[] p : new String[][]{{"markt"}, {"markt", "zeigen"}, {"markt", "handbuch"}, {"markt", "helfer"},
                {"werkstatt"}, {"werkstatt", "abgeben"}, {"werkstatt", "abholen"}, {"tierheim"}, {"tierheim", "kaufen"}}) {
            assertTrue(node(p).canUse(spieler), "/" + String.join(" ", p) + " muss für alle gehen");
        }
    }

    @Test
    void verwaltungNurFuerSpielleiter() {
        CommandSourceStack spieler = source(PermissionSet.NO_PERMISSIONS);
        CommandSourceStack moderator = source(LevelBasedPermissionSet.MODERATOR);
        CommandSourceStack spielleiter = source(LevelBasedPermissionSet.GAMEMASTER);
        for (String admin : List.of("admin", "planer", "stand", "zone", "event", "gelaende", "auftraege", "laden", "lager",
                "werkstatt", "tierheim", "zeit", "advent", "reload", "speichern")) {
            CommandNode<CommandSourceStack> n = node("markt", admin);
            assertFalse(n.canUse(spieler), "/markt " + admin + " darf Spielern nicht offenstehen");
            assertFalse(n.canUse(moderator), "/markt " + admin + " erst ab Spielleiter");
            assertTrue(n.canUse(spielleiter), "/markt " + admin + " für Spielleiter");
        }
    }

    @Test
    void unterbefehleVollstaendig() {
        assertEquals(List.of("liste", "neu", "info", "verkauf", "ankauf", "ware", "import", "lieferung", "lieferzeit", "bestand",
                "entfernen", "untertitel", "auf", "zu", "loeschen", "oeffnen"), children(node("markt", "laden")));
        assertEquals(children(LadenCommands.laden().build()), children(node("markt", "laden")));
        assertEquals(children(BrandtCommands.werkstattPlayer().build()), children(node("werkstatt")));
        assertEquals(List.of("liste", "abholen", "abgeben"), children(node("werkstatt")));
        assertEquals(List.of("konto", "bar", "marke"), children(node("werkstatt", "abgeben")));
        assertEquals(children(BrandtCommands.tierheimPlayer().build()), children(node("tierheim")));
        for (String sub : List.of("start", "stop")) assertNotNull(node("markt", "event").getChild(sub), "/markt event " + sub);
    }

    @Test
    void konsoleOhneSpieler() throws Exception {
        List<String> out = new ArrayList<>();
        CommandSourceStack konsole = source(console(out), LevelBasedPermissionSet.OWNER);
        assertEquals(0, dispatcher.execute("markt zeigen", konsole), "Spielerbefehl von der Konsole tut nichts");
        assertEquals(List.of("Nur im Spiel."), out);

        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
        d.register(Commands.literal("hallo").executes(c -> CommandSupport.say(c, "Hallo Markt")));
        d.register(Commands.literal("planer").executes(c -> CommandSupport.admin(c, Views.Action.of("area_set"))));
        out.clear();
        assertEquals(1, d.execute("hallo", konsole));
        assertEquals(0, d.execute("planer", konsole), "Admin-Aktion braucht einen Spieler");
        assertEquals(List.of("Hallo Markt", "Nur im Spiel."), out);
    }
}
