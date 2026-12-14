package de.twogg.markt.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import de.twogg.markt.core.MarktConfig.AdventDay;
import de.twogg.markt.core.MarktConfig.BuyerItem;
import de.twogg.markt.core.MarktConfig.JobTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Vorlagen der Einstellungen: Weihnachtsmarkt-Werte für Winterland, Brandts Lager, alte Beispielaufträge. */
public final class MarktDefaults {
    private MarktDefaults() {}

    /** Verzauberungsbuch als Stapel-JSON (Datenkomponente {@code minecraft:stored_enchantments}). */
    static JsonElement book(String enchantment, int level) {
        return JsonParser.parseString("{\"id\":\"minecraft:enchanted_book\",\"count\":1,\"components\":"
                + "{\"minecraft:stored_enchantments\":{\"minecraft:" + enchantment + "\":" + level + "}}}");
    }

    private static LagerItem bookItem(String enchantment, int level, String name, double price, long weekly) {
        LagerItem i = new LagerItem("minecraft:enchanted_book", name, 1, price, weekly);
        i.stack = book(enchantment, level);
        i.spread = 0;   // seit 0.7.0.s1: Bücher nur verkaufen (Dorfbewohner der Farmwelt liefern sie fast umsonst)
        return i;
    }

    /**
     * Vorlage für Brandts Lager (Verkaufsliste der Serverleitung, 0.6.0). Preisgefüge: Stundenlohn 1,5 WLC (Stechuhr),
     * Woche aktiv ≈ 30–40 WLC. Massengüter kosten Minuten, Seltenes (Reparatur, Schallplatten, Besätze, Drachenatem)
     * Stunden bis Tage Arbeit. Wochenbestand für 42 Spieler. Je Stück nie billiger, als die Ankaufstelle der Vorlage
     * für dasselbe (oder daraus geschmolzene) Item zahlt – sonst lohnt „bei Brandt kaufen, dort abgeben“ (Test).
     */
    public static LagerConfig defaultLager() {
        LagerConfig l = new LagerConfig();
        List<LagerItem> w = l.items;
        // --- Items
        w.add(new LagerItem("minecraft:raw_iron", "Rohes Eisen", 8, 4.8, 640));
        w.add(new LagerItem("minecraft:raw_copper", "Rohes Kupfer", 16, 1.6, 1024));
        w.add(new LagerItem("minecraft:raw_gold", "Rohes Gold", 8, 6.4, 336));
        w.add(new LagerItem("autumnal_winterly:raw_platinum", "Rohes Platin", 4, 6.0, 168));
        w.add(new LagerItem("minecraft:emerald", "Smaragd", 1, 0.8, 256));
        w.add(new LagerItem("minecraft:redstone", "Redstone-Staub", 32, 1.2, 2048));
        w.add(new LagerItem("minecraft:lapis_lazuli", "Lapislazuli", 16, 1.2, 1024));
        w.add(new LagerItem("minecraft:coal", "Kohle", 32, 1.0, 2048));
        w.add(new LagerItem("minecraft:diamond", "Diamant", 1, 4.0, 84));
        w.add(new LagerItem("minecraft:string", "Faden", 16, 0.6, 1024));
        w.add(new LagerItem("minecraft:glowstone_dust", "Glowstone-Staub", 16, 1.2, 672));
        w.add(new LagerItem("minecraft:nether_wart", "Netherwarze", 16, 0.8, 672));
        w.add(new LagerItem("minecraft:magma_cream", "Magmacreme", 4, 1.2, 168));
        w.add(new LagerItem("minecraft:blaze_rod", "Lohenrute", 1, 0.8, 128));
        w.add(new LagerItem("minecraft:quartz", "Netherquarz", 32, 1.6, 1344));
        w.add(new LagerItem("minecraft:slime_ball", "Schleimball", 8, 1.2, 336));
        w.add(new LagerItem("minecraft:honeycomb", "Honigwabe", 8, 3.2, 336));
        w.add(new LagerItem("minecraft:amethyst_shard", "Amethystscherbe", 8, 0.8, 512));
        w.add(new LagerItem("minecraft:leather", "Leder", 8, 1.2, 512));
        w.add(new LagerItem("minecraft:feather", "Feder", 16, 0.6, 672));
        w.add(new LagerItem("minecraft:ink_sac", "Tintenbeutel", 8, 0.8, 336));
        w.add(new LagerItem("minecraft:ghast_tear", "Ghastträne", 1, 2.0, 32));
        w.add(new LagerItem("minecraft:dragon_breath", "Drachenatem", 1, 3.0, 32));
        w.add(new LagerItem("minecraft:dried_ghast", "Ausgetrockneter Ghast", 1, 8.0, 8));
        w.add(bookItem("mending", 1, "Verzauberungsbuch: Reparatur", 25.0, 4));
        w.add(bookItem("unbreaking", 3, "Verzauberungsbuch: Haltbarkeit III", 6.0, 8));
        w.add(bookItem("efficiency", 4, "Verzauberungsbuch: Effizienz IV", 5.0, 8));
        w.add(bookItem("swift_sneak", 3, "Verzauberungsbuch: Huschen III", 20.0, 2));
        w.add(new LagerItem("minecraft:music_disc_pigstep", "Schallplatte „Pigstep“", 1, 12.0, 2));
        w.add(new LagerItem("minecraft:music_disc_tears", "Schallplatte „Tears“", 1, 15.0, 2));
        w.add(new LagerItem("minecraft:rib_armor_trim_smithing_template", "Rüstungsbesatz „Rippe“", 1, 10.0, 2));
        w.add(new LagerItem("minecraft:snout_armor_trim_smithing_template", "Rüstungsbesatz „Schnauze“", 1, 10.0, 2));
        w.add(new LagerItem("minecraft:spire_armor_trim_smithing_template", "Rüstungsbesatz „Turmspitze“", 1, 15.0, 2));
        w.add(new LagerItem("minecraft:chorus_fruit", "Chorusfrucht", 16, 1.2, 672));
        w.add(new LagerItem("minecraft:shulker_shell", "Shulkerschale", 1, 4.0, 32));
        w.add(new LagerItem("minecraft:piglin_banner_pattern", "Bannervorlage „Schnauze“", 1, 4.0, 4));
        w.add(new LagerItem("minecraft:sugar_cane", "Zuckerrohr", 32, 0.6, 1344));
        String[][] dyes = {{"white", "Weißer"}, {"light_gray", "Hellgrauer"}, {"gray", "Grauer"}, {"black", "Schwarzer"},
                {"brown", "Brauner"}, {"red", "Roter"}, {"orange", "Oranger"}, {"yellow", "Gelber"}, {"lime", "Hellgrüner"},
                {"green", "Grüner"}, {"cyan", "Türkiser"}, {"light_blue", "Hellblauer"}, {"blue", "Blauer"},
                {"purple", "Violetter"}, {"magenta", "Magenta"}, {"pink", "Rosa"}};
        for (String[] d : dyes) w.add(new LagerItem("minecraft:" + d[0] + "_dye", d[1] + " Farbstoff", 16, 0.6, 672));
        w.add(new LagerItem("minecraft:pumpkin_seeds", "Kürbiskerne", 16, 0.3, 672));
        w.add(new LagerItem("minecraft:melon_seeds", "Melonenkerne", 16, 0.3, 672));
        w.add(new LagerItem("minecraft:beetroot_seeds", "Rote-Bete-Samen", 16, 0.3, 672));
        w.add(new LagerItem("autumnal_winterly:winterberry_seeds", "Winterbeeren-Samen", 16, 0.6, 672));
        w.add(new LagerItem("minecraft:bone", "Knochen", 16, 1.2, 672));
        w.add(new LagerItem("minecraft:lava_bucket", "Lavaeimer", 1, 1.5, 42));
        // --- Blöcke (je 64 Stück)
        w.add(new LagerItem("minecraft:cobblestone", "Bruchstein", 64, 0.4, 10752));
        w.add(new LagerItem("minecraft:gravel", "Kies", 64, 0.6, 4096));
        w.add(new LagerItem("minecraft:sand", "Sand", 64, 0.6, 6144));
        w.add(new LagerItem("minecraft:dirt", "Erde", 64, 0.3, 6144));
        w.add(new LagerItem("minecraft:blackstone", "Schwarzstein", 64, 0.8, 4096));
        w.add(new LagerItem("minecraft:netherrack", "Netherrack", 64, 0.3, 4096));
        w.add(new LagerItem("minecraft:basalt", "Basalt", 64, 0.8, 4096));
        w.add(new LagerItem("minecraft:tuff", "Tuffstein", 64, 0.6, 4096));
        w.add(new LagerItem("minecraft:andesite", "Andesit", 64, 0.5, 4096));
        w.add(new LagerItem("minecraft:diorite", "Diorit", 64, 0.5, 4096));
        w.add(new LagerItem("minecraft:granite", "Granit", 64, 0.5, 4096));
        String[][] trees = {{"minecraft:oak", "Eichen", "2.0", "4096"}, {"minecraft:spruce", "Fichten", "2.0", "4096"},
                {"minecraft:birch", "Birken", "2.0", "4096"}, {"minecraft:jungle", "Tropenbaum", "2.0", "2688"},
                {"minecraft:acacia", "Akazien", "2.0", "2688"}, {"minecraft:dark_oak", "Schwarzeichen", "2.0", "2688"},
                {"minecraft:mangrove", "Mangroven", "2.4", "2688"}, {"minecraft:cherry", "Kirsch", "2.4", "2688"},
                {"minecraft:pale_oak", "Blasseichen", "2.4", "2688"}, {"autumnal_winterly:fir", "Tannen", "2.4", "2688"},
                {"arts_and_crafts:cork", "Kork", "2.4", "2688"}};
        for (String[] t : trees) w.add(new LagerItem(t[0] + "_log", t[1] + "stamm", 64, Double.parseDouble(t[2]), Long.parseLong(t[3])));
        for (String[] t : trees) w.add(new LagerItem(t[0] + "_leaves", t[1] + "laub", 64, 0.6, 2688));
        w.add(new LagerItem("minecraft:azalea_leaves", "Azaleenlaub", 64, 0.6, 2688));
        w.add(new LagerItem("minecraft:flowering_azalea_leaves", "Blühendes Azaleenlaub", 64, 0.6, 2688));
        w.add(new LagerItem("minecraft:white_wool", "Weiße Wolle", 16, 0.8, 1024));
        w.add(new LagerItem("autumnal_winterly:kaolin", "Kaolin", 64, 0.8, 2688));
        w.add(new LagerItem("arts_and_crafts:gypsum", "Gips", 64, 0.8, 2688));
        w.add(new LagerItem("minecraft:calcite", "Calcit", 64, 1.0, 2688));
        w.add(new LagerItem("minecraft:clay", "Tonblock", 64, 1.6, 2688));
        w.add(new LagerItem("minecraft:terracotta", "Keramik", 64, 1.6, 2688));
        w.add(new LagerItem("arts_and_crafts:soapstone", "Speckstein", 64, 0.8, 2688));
        w.add(new LagerItem("minecraft:glass", "Glas", 64, 1.6, 4096));
        w.add(new LagerItem("minecraft:moss_block", "Moosblock", 64, 1.0, 2688));
        w.add(new LagerItem("minecraft:red_sand", "Roter Sand", 64, 0.8, 2688));
        w.add(new LagerItem("minecraft:soul_sand", "Seelensand", 64, 1.0, 2688));
        w.add(new LagerItem("minecraft:soul_soil", "Seelenerde", 64, 1.0, 2688));
        w.add(new LagerItem("minecraft:end_stone", "Endstein", 64, 1.6, 2688));
        return l;
    }

    /** Vorlage des Auftrags-Pools bis 0.5.2 (Beispielaufträge). Seit 0.6.0 startet das Brett leer; nur für die Migration. */
    public static List<JobTemplate> winterlandJobPool() {
        List<JobTemplate> j = new ArrayList<>();
        j.add(new JobTemplate("Brennholz für die Glühweinbude", "minecraft:spruce_log", 32, 2.0));
        j.add(new JobTemplate("Lebkuchen für den Süßwarenstand", "minecraft:cookie", 24, 2.0));
        j.add(new JobTemplate("Kürbiskuchen für das Markt-Café", "minecraft:pumpkin_pie", 6, 2.0));
        j.add(new JobTemplate("Tannengrün für die Dekoration", "minecraft:spruce_leaves", 32, 1.0));
        j.add(new JobTemplate("Laternen für die Gassen", "minecraft:lantern", 4, 2.0));
        j.add(new JobTemplate("Kerzen für die Krippe", "minecraft:candle", 8, 2.0));
        j.add(new JobTemplate("Wolle für Mützen und Schals", "minecraft:white_wool", 16, 1.5));
        j.add(new JobTemplate("Fisch für die Fischbude", "minecraft:cod", 10, 1.5));
        j.add(new JobTemplate("Glasflaschen für den Punsch", "minecraft:glass_bottle", 16, 1.0));
        j.add(new JobTemplate("Süßbeeren für die Marmelade", "minecraft:sweet_berries", 32, 1.5));
        j.add(new JobTemplate("Schneebälle für die Wurfbude", "minecraft:snowball", 64, 0.5));
        j.add(new JobTemplate("Eisblöcke für die Eisbahn", "minecraft:ice", 24, 1.5));
        j.add(new JobTemplate("Honig für den Met", "minecraft:honey_bottle", 4, 2.0));
        j.add(new JobTemplate("Papier für Geschenke", "minecraft:paper", 24, 1.0));
        j.add(new JobTemplate("Äpfel für Bratäpfel", "minecraft:apple", 12, 1.5));
        j.add(new JobTemplate("Kohle für die Maronenröster", "minecraft:charcoal", 16, 1.5));
        return j;
    }

    /** Stammt ein Auftrag (Titel + Item) aus der alten Beispiel-Vorlage? Selbst angelegte Vorlagen bleiben. */
    public static boolean isSampleJob(String title, String item) {
        for (JobTemplate t : winterlandJobPool()) if (t.title.equals(title) && t.item.equals(item)) return true;
        return false;
    }

    /** Vorlage mit Weihnachtsmarkt-Werten für Winterland (Kurs 10 €: 1 WLC ≈ 10 €, Stundenlohn 1,5 WLC). */
    public static MarktConfig defaults() {
        MarktConfig c = new MarktConfig();
        List<BuyerItem> b = c.buyer.items;
        // Fichtenholz, Kohle, Wolle verkauft auch das Materiallager (beispiele/materiallager.json): Ankauf je Stück
        // höchstens dessen niedrigster Verkaufspreis, sonst lohnt „dort kaufen, hier abgeben“ (seit 0.5.2)
        b.add(new BuyerItem("minecraft:spruce_log", "Fichtenholz", 8, 0.1, 64, 32));
        b.add(new BuyerItem("minecraft:coal", "Kohle", 8, 0.1, 32, 16));
        b.add(new BuyerItem("minecraft:cookie", "Lebkuchen", 4, 0.2, 48, 24));
        b.add(new BuyerItem("minecraft:bread", "Brot", 2, 0.2, 32, 16));
        b.add(new BuyerItem("minecraft:pumpkin_pie", "Kürbiskuchen", 1, 0.3, 24, 12));
        b.add(new BuyerItem("minecraft:sweet_berries", "Süßbeeren", 8, 0.2, 48, 24));
        b.add(new BuyerItem("minecraft:apple", "Äpfel", 4, 0.3, 32, 16));
        b.add(new BuyerItem("minecraft:cod", "Kabeljau", 2, 0.3, 32, 16));
        b.add(new BuyerItem("minecraft:salmon", "Lachs", 2, 0.4, 24, 12));
        b.add(new BuyerItem("minecraft:white_wool", "Wolle", 16, 0.3, 8, 4));
        b.add(new BuyerItem("minecraft:honey_bottle", "Honig", 1, 0.4, 16, 8));
        b.add(new BuyerItem("minecraft:candle", "Kerzen", 2, 0.4, 16, 8));
        b.add(new BuyerItem("minecraft:iron_ingot", "Eisenbarren", 1, 0.3, 32, 16));
        b.add(new BuyerItem("minecraft:ice", "Eisblöcke", 8, 0.2, 32, 16));

        // Seit 0.6.0 ohne Beispielaufträge: Das Brett zeigt nur, was Admins in den Pool schreiben oder Spieler aushängen
        c.lager = defaultLager();
        c.configVersion = MarktConfig.VERSION;

        List<AdventDay> a = c.event.adventDays;
        String[][] items = {{"minecraft:cookie", "8"}, {"minecraft:candle", "2"}, {"minecraft:pumpkin_pie", "2"}, {"minecraft:lantern", "2"},
                {"minecraft:honey_bottle", "1"}, {"minecraft:sweet_berries", "16"}, {"minecraft:firework_rocket", "4"}, {"minecraft:cake", "1"}};
        for (int d = 1; d <= 24; d++) {
            if (d == 6) a.add(new AdventDay(d, 3.0, "minecraft:cookie", 12, "Nikolaus!"));
            else if (d == 24) a.add(new AdventDay(d, 10.0, "minecraft:cake", 1, "Frohe Weihnachten!"));
            else if (d % 3 == 0) a.add(new AdventDay(d, 1.5, "", 0, ""));
            else {
                String[] it = items[d % items.length];
                a.add(new AdventDay(d, 0.5, it[0], Integer.parseInt(it[1]), ""));
            }
        }
        return c;
    }

    /** Türchen auf die Vorlage zurücksetzen (seit 0.6.0); {@code day = 0}: alle 24. */
    public static void resetAdvent(MarktConfig c, int day) {
        List<AdventDay> tpl = defaults().event.adventDays;
        if (day == 0) {
            c.event.adventDays = tpl;
            return;
        }
        c.event.adventDays.removeIf(d -> d.day == day);
        for (AdventDay d : tpl) if (d.day == day) c.event.adventDays.add(d);
        c.event.adventDays.sort(Comparator.comparingInt(x -> x.day));
    }
}
