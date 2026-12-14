package de.twogg.markt.net;

/**
 * Kennungen der Markt-Fenster ({@code Views.View.screen}, {@code Views.Action.screen}): dieselben Zeichenketten auf
 * Server und Client. Sie stehen im Netzwerkprotokoll – nicht umbenennen, sonst verstehen sich alte und neue Clients
 * nicht mehr.
 */
public final class Screens {
    private Screens() {}

    /** Alle Stände ({@code /markt}, Standschild). */
    public static final String MARKET = "market";
    /** Verkaufstheke eines Stands. */
    public static final String SHOP = "shop";
    /** Ankaufstelle. */
    public static final String BUYER = "buyer";
    /** NPC-Laden (auch Brandts Lager mit Zusatzreitern). */
    public static final String LADEN = "laden";
    /** Auftragsbrett. */
    public static final String BOARD = "board";
    /** Marktverwaltung. */
    public static final String ADMIN = "admin";
    /** Losbude. */
    public static final String LOTTERY = "lottery";
    /** Adventskalender. */
    public static final String ADVENT = "advent";
    /** Markt-Handbuch. */
    public static final String HANDBUCH = "handbuch";
}
