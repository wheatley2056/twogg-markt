package de.twogg.markt.core;

import com.google.gson.JsonElement;

/** Eine Ware in Brandts Lager. Bestände in Stück, Preis in Coins je Einheit ({@code unit} Stück) beim Wochenbestand. */
public final class LagerItem {
    /** Item-ID (z. B. {@code minecraft:coal}); bei {@link #stack} nur zur Anzeige in Meldungen. */
    public String item = "";
    /** Optional: kompletter Stapel mit Daten (Verzauberungsbücher …); gehandelt wird dann nur genau dieses Item. */
    public JsonElement stack;
    /** Anzeigename; leer = Name des Items. */
    public String name = "";
    /** Stück pro Kauf/Verkauf. */
    public int unit = 1;
    /**
     * Coins je Einheit, die die erste Einheit kostet, wenn der Bestand beim Wochenbestand steht (so steht es dann im
     * Fenster). Leeres Lager etwa doppelt, volles Lager etwa halb so teuer. Siehe {@link #baseTenths(double)}.
     */
    public double price = 0.1;
    /** Wochenbestand (Soll) in Stück: so weit füllt der Nachschub jeden Sonntag auf. */
    public long weekly = 64;
    /** Lagerplatz in Stück (Obergrenze für Verkäufe der Spieler); 0 = weekly × capacityFactor. */
    public long capacity;
    /**
     * Eigener Ankauffaktor (seit 0.7.0.s1): −1 = {@code lager.spread} gilt, 0 = Brandt kauft die Ware nicht an (nur
     * Verkauf), sonst wie {@code lager.spread} (höchstens 0,95).
     */
    public double spread = -1;

    public LagerItem() {}

    public LagerItem(String item, String name, int unit, double price, long weekly) {
        this.item = item;
        this.name = name;
        this.unit = unit;
        this.price = price;
        this.weekly = weekly;
    }

    /** Lagerplatz in Stück: eigener Wert oder Wochenbestand × Faktor, auf ganze Einheiten aufgerundet, mindestens eine Einheit über dem Soll. */
    public long capacity(double factor) {
        int u = Math.max(1, unit);
        long cap = capacity > 0 ? capacity : (long) Math.ceil(Math.max(0, weekly) * Math.max(1, factor));
        cap = Math.max(cap, Math.max(0, weekly) + u);
        return (cap + u - 1) / u * u;
    }

    /**
     * Grundpreis der Ware in Zehnteln (Preisfaktor 1 genau beim Soll), so gewählt, dass die erste Einheit beim
     * Wochenbestand höchstens {@link #price} kostet – Brandt rechnet je Einheit zum Bestand nach der Entnahme und rundet
     * auf, ohne diese Umrechnung stünde z. B. Bruchstein mit 0,5 statt 0,4 im Fenster.
     */
    public long baseTenths(double factor) {
        long want = Math.max(1, MarketMath.tenths(price));
        long cap = capacity(factor), target = Math.min(cap, Math.max(0, weekly));
        int u = Math.max(1, unit);
        double f = StockMath.factor(target - u, target, cap);
        long b = Math.max(1, (long) Math.floor(want / f));
        while (b > 1 && StockMath.nextSellPrice(b, target, target, cap, u) > want) b--;
        while (StockMath.nextSellPrice(b + 1, target, target, cap, u) <= want) b++;
        return b;
    }

    @Override
    public String toString() {
        return item + (stack == null ? "" : " " + stack);
    }
}
