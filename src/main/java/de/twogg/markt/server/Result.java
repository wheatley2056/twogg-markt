package de.twogg.markt.server;

/**
 * Ausgang einer Spieleraktion aus einem Markt-Fenster: Meldung für die Statuszeile, ob es ein Fehler war, und
 * optional die Seite, die danach offen sein soll ({@code ""} = unverändert). Einheitlich für alle Fensterdienste;
 * {@link Reply} bleibt nur dort, wo dieselbe Logik in den Chat oder ins Fenster antwortet.
 */
public record Result(String msg, boolean error, String page) {
    public static Result ok(String msg) {
        return new Result(msg, false, "");
    }

    public static Result fail(String msg) {
        return new Result(msg, true, "");
    }
}
