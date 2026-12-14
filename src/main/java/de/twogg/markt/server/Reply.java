package de.twogg.markt.server;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Wohin Brandt antwortet (seit 0.7.0): in den Chat (Chat-Menüs, {@code /werkstatt}, {@code /tierheim}) oder in die
 * Fußzeile von Brandts Fenster. Im Fenster gehen nur Erfolgsmeldungen zusätzlich in den Chat.
 */
interface Reply {
    void ok(Component text);

    void fail(String text);

    /** Antwort fürs Fenster: letzte Meldung merken, Erfolge auch im Chat. */
    final class Window implements Reply {
        private final Consumer<Component> chat;
        String message = "";
        boolean error;

        Window(Consumer<Component> chat) {
            this.chat = chat;
        }

        @Override
        public void ok(Component text) {
            if (!error) message = text.getString();
            chat.accept(text);
        }

        @Override
        public void fail(String text) {
            message = text;
            error = true;
        }
    }

    /** Brandts Stimme im Chat: „Name: “ in Gold, Text gelb, Fehler rot. Der Name wird bei jeder Meldung neu gelesen. */
    final class Npc {
        private final Supplier<String> name;

        Npc(Supplier<String> name) {
            this.name = name;
        }

        MutableComponent prefix() {
            return Component.literal(name.get() + ": ").withStyle(ChatFormatting.GOLD);
        }

        void say(ServerPlayer p, Component text) {
            p.sendSystemMessage(prefix().append(text));
        }

        void say(ServerPlayer p, String text) {
            say(p, Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }

        void fail(ServerPlayer p, String text) {
            p.sendSystemMessage(prefix().append(Component.literal(text).withStyle(ChatFormatting.RED)));
        }

        /** Antworten in den Chat (Chat-Menü, {@code /werkstatt}, {@code /tierheim}). */
        Reply chat(ServerPlayer p) {
            return new Reply() {
                @Override
                public void ok(Component text) {
                    say(p, text);
                }

                @Override
                public void fail(String text) {
                    Npc.this.fail(p, text);
                }
            };
        }

        /** Antworten in Brandts Fenster (Fußzeile); Erfolge zusätzlich im Chat. */
        Window window(ServerPlayer p) {
            return new Window(text -> say(p, text));
        }
    }
}
