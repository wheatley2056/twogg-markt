package de.twogg.markt.server;

import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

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
}
