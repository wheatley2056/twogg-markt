package de.twogg.markt.api;

import de.twogg.markt.server.WerkstattService;

import java.util.UUID;

/**
 * Öffentliche Schnittstelle von Brandts Werkstatt für andere Mods (seit 0.6.1.s1). TwoGG Icebreaker ruft sie per
 * Reflection auf, wenn ein Spieler die Mindestschicht des Tages geleistet hat – ohne harte Abhängigkeit. Nur im
 * Server-Thread aufrufen. Signaturen bleiben stabil.
 */
public final class MarktWerkstatt {
    private MarktWerkstatt() {}

    /**
     * Eine Werkstattmarke gutschreiben (macht einen Werkstatt-Auftrag gratis). Derselbe {@code key} zählt nur einmal
     * (z. B. {@code "icebreaker:2026-11-29"}); {@code null} = ohne Prüfung. Ist der Spieler offline, meldet Brandt die
     * Marke beim nächsten Login.
     *
     * @param name Spielername (für Listen), darf {@code null} sein
     * @return Marken des Spielers danach (&gt; 0); 0 = dieser Schlüssel wurde schon vergeben; −1 = Markt nicht gestartet,
     *         Werkstatt oder Marken abgeschaltet
     */
    public static int giveToken(UUID player, String name, String key) {
        return WerkstattService.grantToken(player, name, key, null);
    }

    /**
     * Wie {@link #giveToken(UUID, String, String)}; {@code announced = false}: Brandt sagt dem Spieler selbst Bescheid
     * (gleich, wenn er online ist, sonst beim nächsten Login), {@code true}: der Aufrufer hat schon eine Meldung geschickt.
     */
    public static int giveToken(UUID player, String name, String key, boolean announced) {
        return WerkstattService.grantToken(player, name, key, announced);
    }

    /** Marken des Spielers; −1 = Markt nicht gestartet oder Werkstatt abgeschaltet. */
    public static int tokens(UUID player) {
        return WerkstattService.tokens(player);
    }
}
