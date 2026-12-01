package de.twogg.markt.core;

/**
 * Passt gekaufte Ware ins Inventar? (seit 0.7.0.s1) Vorher fiel, was nicht passte, vor die Füße – bezahlt war es
 * trotzdem. Gerechnet wird vorsichtig: nur freie Plätze und angefangene Stapel derselben Ware im Hauptinventar.
 */
public final class Fit {
    private Fit() {}

    /**
     * Stück, die noch ins Inventar passen.
     *
     * @param freeSlots  leere Plätze
     * @param maxStack   größter Stapel der Ware
     * @param sameCounts Stückzahlen angefangener Stapel derselben Ware (Item und Daten gleich)
     */
    public static long room(int freeSlots, int maxStack, int... sameCounts) {
        int max = Math.max(1, maxStack);
        long n = (long) Math.max(0, freeSlots) * max;
        for (int c : sameCounts) n += Math.max(0, max - c);
        return n;
    }

    /** So viele Käufe zu je {@code perBuy} Stück passen: höchstens {@code wanted}. */
    public static int buys(long room, int perBuy, int wanted) {
        return (int) Math.max(0, Math.min(wanted, room / Math.max(1, perBuy)));
    }
}
