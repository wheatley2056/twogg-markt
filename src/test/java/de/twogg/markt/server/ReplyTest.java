package de.twogg.markt.server;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Reply}: Fußzeile in Brandts Fenster und Brandts Name vor jeder Meldung. */
class ReplyTest {
    @Test
    void fensterZeigtErfolgUndBehaeltFehler() {
        List<String> chat = new ArrayList<>();
        Reply.Window w = new Reply.Window(c -> chat.add(c.getString()));
        assertEquals("", w.message);
        w.ok(Component.literal("Abgegeben."));
        assertEquals("Abgegeben.", w.message);
        assertFalse(w.error);
        w.fail("Inventar voll.");
        w.ok(Component.literal("Teil 2 abgeholt."));
        assertEquals("Inventar voll.", w.message, "ein Fehler bleibt in der Fußzeile stehen");
        assertTrue(w.error);
        assertEquals(List.of("Abgegeben.", "Teil 2 abgeholt."), chat, "Erfolge auch im Chat, Fehler nicht");
    }

    @Test
    void nameWirdJedesMalNeuGelesen() {
        AtomicReference<String> name = new AtomicReference<>("Brandt");
        Reply.Npc npc = new Reply.Npc(name::get);
        assertEquals("Brandt: ", npc.prefix().getString());
        name.set("Meister Brandt");
        assertEquals("Meister Brandt: ", npc.prefix().getString(), "Config-Änderung (npc) gilt sofort");
    }
}
