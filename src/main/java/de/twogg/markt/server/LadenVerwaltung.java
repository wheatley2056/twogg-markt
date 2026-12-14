package de.twogg.markt.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.Laden;
import de.twogg.markt.core.MarketMath;
import de.twogg.markt.core.Offer;
import de.twogg.markt.core.StockMath;
import de.twogg.markt.data.Stacks;
import de.twogg.markt.data.Store;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Läden verwalten (Befehle {@code /markt laden …}): anlegen, Zeilen aus der Hand, Waren mit Lager, Import aus Datei. */
public final class LadenVerwaltung {
    private LadenVerwaltung() {}

    /** Brandts Lager hat seit 0.6.0 keinen unbegrenzten Vorrat und keinen festen Ankauf mehr. */
    static final String LAGER_FIXED = "Brandts Lager führt nur Waren mit Bestand: Liste in config/twogg-markt/markt.json unter „lager.items“, "
            + "danach /markt reload (oder einzeln /markt laden ware).";

    /**
     * Warenliste aus {@code config/twogg-markt/<datei>.json} laden: {@code {"lieferung": {"tag": "MONDAY", "zeit":
     * "06:00"}, "spread": 0.6, "waren": [{"item": "minecraft:coal", "name": "…", "einheit": 16, "preis": 0.8,
     * "lager": 1024, "soll": 512}, {"stack": {…ItemStack-JSON mit Daten…}, …}]}}. Unbekannte Items werden gemeldet.
     */
    public static List<String> importFile(HolderLookup.Provider reg, Laden l, String file) {
        List<String> out = new ArrayList<>();
        Path f = Store.configFile().getParent().resolve(file.endsWith(".json") ? file : file + ".json");
        JsonObject root;
        try {
            root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
        } catch (Exception e) {
            out.add("Datei nicht lesbar: " + f + " (" + e.getMessage() + ")");
            return out;
        }
        String note = null;
        if (root.has("spread")) {
            // NaN/unendlich ablehnen (sonst scheitert das Speichern), höchstens 0,95 (seit 0.5.2)
            double sp;
            try {
                sp = root.get("spread").getAsDouble();
            } catch (RuntimeException e) {
                sp = Double.NaN;
            }
            if (!Double.isFinite(sp) || sp < 0) {
                out.add("Datei nicht übernommen: „spread“ muss eine Zahl von 0 bis " + StockMath.MAX_SPREAD + " sein.");
                return out;
            }
            if (sp > StockMath.MAX_SPREAD) note = "„spread“ " + sp + " auf " + StockMath.MAX_SPREAD + " begrenzt.";
            l.spread = StockMath.spread(sp);
        }
        if (root.has("lieferung")) {
            var d = root.getAsJsonObject("lieferung");
            if (d.has("tag")) l.deliveryDay = d.get("tag").getAsString();
            if (d.has("zeit")) l.deliveryTime = d.get("zeit").getAsString();
            if (d.has("zone")) l.zone = d.get("zone").getAsString();
        }
        int ok = 0;
        for (var el : root.getAsJsonArray("waren")) {
            var o = el.getAsJsonObject();
            ItemStack proto;
            String label = o.has("item") ? o.get("item").getAsString() : String.valueOf(o.get("stack"));
            if (o.has("stack")) {
                proto = Stacks.fromJson(reg, o.get("stack"));
            } else {
                var item = Stacks.item(label.contains(":") ? label : "minecraft:" + label);
                proto = item == null ? ItemStack.EMPTY : new ItemStack(item);
            }
            if (proto.isEmpty()) {
                out.add("übersprungen (unbekannt): " + label);
                continue;
            }
            double preis;
            int einheit;
            long lager, soll;
            try {
                preis = o.get("preis").getAsDouble();
                einheit = o.has("einheit") ? o.get("einheit").getAsInt() : 1;
                lager = o.has("lager") ? o.get("lager").getAsLong() : 64;
                soll = o.has("soll") ? o.get("soll").getAsLong() : 32;
            } catch (RuntimeException e) {
                preis = Double.NaN;
                einheit = 0;
                lager = soll = 0;
            }
            // NaN/unendlich und fehlende Zahlen ablehnen (seit 0.5.2)
            if (!Double.isFinite(preis) || MarketMath.tenths(preis) <= 0 || preis > 1_000_000) {
                out.add("übersprungen (Preis fehlt oder ungültig): " + label);
                continue;
            }
            putWare(reg, l, proto, o.has("name") ? o.get("name").getAsString() : null, preis, einheit, lager, soll);
            ok++;
        }
        out.add(0, ok + " Waren übernommen" + (out.isEmpty() ? "." : ", " + out.size() + " übersprungen:"));
        if (note != null) out.add(note);
        MarktRuntime.markDirty();
        return out;
    }

    public static String create(String id, String name) {
        if (!id.matches("[a-z0-9_]{1,32}")) return "ID nur aus a–z, 0–9, _ (höchstens 32 Zeichen).";
        if (MarktRuntime.data().laeden.containsKey(id)) return "Den Laden „" + id + "“ gibt es schon.";
        Laden l = new Laden();
        l.id = id;
        l.name = name;
        MarktRuntime.data().laeden.put(id, l);
        MarktRuntime.markDirty();
        return null;
    }

    /** Ware aus der Hand anbieten. @return Meldung */
    public static String addSell(ServerPlayer p, Laden l, double coins, int count) {
        return addSell(p.level().registryAccess(), p.getMainHandItem(), l, coins, count);
    }

    /** Ware {@code hand} (Vorlage, Anzahl egal) anbieten. */
    public static String addSell(HolderLookup.Provider reg, ItemStack hand, Laden l, double coins, int count) {
        if (LagerService.isLager(l)) return LAGER_FIXED;
        if (hand.isEmpty()) return "Nimm die Ware in die Hand (oder gib die Item-ID an).";
        long price = MarketMath.tenths(coins);
        if (price <= 0) return "Preis mindestens 0,1.";
        Offer o = new Offer();
        o.id = "v" + (l.nextOffer++);
        o.item = Stacks.toJson(reg, hand.copyWithCount(1));
        o.name = hand.getHoverName().getString();
        o.count = Math.max(1, Math.min(64 * 9, count));
        o.price = price;
        l.sells.add(o);
        MarktRuntime.markDirty();
        return "Verkauf " + o.id + ": " + o.count + "× " + o.name + " für " + MarktRuntime.fmt(price) + ".";
    }

    /** Ankauf der Item-Art in der Hand. @return Meldung */
    public static String addBuy(ServerPlayer p, Laden l, double coins, int count, int dailyLimit) {
        return addBuy(p.level().registryAccess(), p.getMainHandItem(), l, coins, count, dailyLimit);
    }

    public static String addBuy(HolderLookup.Provider reg, ItemStack hand, Laden l, double coins, int count, int dailyLimit) {
        if (LagerService.isLager(l)) return LAGER_FIXED;
        if (hand.isEmpty()) return "Nimm ein Beispiel der Ware in die Hand (oder gib die Item-ID an).";
        long price = MarketMath.tenths(coins);
        if (price <= 0) return "Preis mindestens 0,1.";
        Laden.Buy b = new Laden.Buy();
        b.id = "a" + (l.nextOffer++);
        b.item = Stacks.toJson(reg, new ItemStack(hand.getItem()));
        b.name = new ItemStack(hand.getItem()).getHoverName().getString();
        b.count = Math.max(1, Math.min(64 * 9, count));
        b.price = price;
        b.dailyLimit = Math.max(0, dailyLimit);
        l.buys.add(b);
        MarktRuntime.markDirty();
        return "Ankauf " + b.id + ": " + b.count + "× " + b.name + " für " + MarktRuntime.fmt(price)
                + (b.dailyLimit > 0 ? " (höchstens " + b.dailyLimit + "× pro Tag)" : "") + ".";
    }

    public static boolean remove(Laden l, String lineId) {
        boolean r = l.sells.removeIf(o -> o.id.equals(lineId)) | l.buys.removeIf(b -> b.id.equals(lineId))
                | l.waren.removeIf(w -> w.id.equals(lineId));
        if (r) MarktRuntime.markDirty();
        return r;
    }

    /** Ware anlegen oder ersetzen (gleiche Vorlage). */
    public static String putWare(HolderLookup.Provider reg, Laden l, ItemStack proto, String name, double coins, int unit,
                                 long capacity, long target) {
        if (proto.isEmpty()) return "Keine Ware.";
        if (!Double.isFinite(coins) || coins > 1_000_000) return "Ungültiger Preis.";
        long base = MarketMath.tenths(coins);
        if (base <= 0) return "Preis mindestens 0,1.";
        JsonElement json = Stacks.toJson(reg, proto.copyWithCount(1));
        Laden.Ware w = null;
        for (Laden.Ware x : l.waren) if (json.equals(x.item)) w = x;
        boolean neu = w == null;
        if (neu) {
            w = new Laden.Ware();
            w.id = "w" + (l.nextOffer++);
            w.item = json;
            l.waren.add(w);
        }
        w.name = name == null || name.isBlank() ? proto.getHoverName().getString() : name;
        w.unit = Math.max(1, Math.min(64 * 9, unit));
        w.base = base;
        w.capacity = Math.max(w.unit, capacity);
        w.target = Math.max(0, Math.min(w.capacity, target));
        if (neu) w.stock = w.target;
        w.stock = Math.min(w.stock, w.capacity);
        MarktRuntime.markDirty();
        return (neu ? "Ware " : "Ware geändert ") + w.id + ": " + w.name + " · " + w.unit + " Stück für " + MarktRuntime.fmt(base)
                + " · Lager " + w.capacity + ", Soll " + w.target;
    }
}
