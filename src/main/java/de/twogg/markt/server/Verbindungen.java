package de.twogg.markt.server;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Was beim Betreten und Verlassen des Servers je Spieler passiert, an einer Stelle. Jeder Dienst, der Zustand je
 * Spieler im Speicher hält (Karte nach UUID), muss in {@link #leave} stehen, sonst wächst die Karte mit jedem Spieler.
 */
public final class Verbindungen {
    private Verbindungen() {}

    /** Spieler ist da (nur bei laufendem Markt). */
    public static void join(ServerPlayer p) {
        Pay.settle(p);
        StallAblauf.join(p);
        EventService.join(p);
        GuideService.join(p);
        WerkstattService.join(p);
    }

    /** Spieler ist weg: alle Einträge je Spieler im Speicher vergessen. */
    public static void leave(UUID id) {
        Sessions.forget(id);
        Outlines.forget(id);
        Protection.forget(id);
        EventService.forget(id);
        WerkstattService.forget(id);
        TierheimService.forget(id);
        BrandtService.forget(id);
        Selections.forget(id);
    }
}
