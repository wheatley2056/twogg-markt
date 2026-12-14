package de.twogg.markt.client;

import de.twogg.markt.net.Screens;
import de.twogg.markt.net.Views;
import net.minecraft.client.Minecraft;

/**
 * Verteilt eine {@link Views.View} vom Server auf das passende Markt-Fenster: Ist dasselbe Fenster schon offen, wird es
 * an Ort und Stelle aktualisiert, sonst ein neues geöffnet.
 */
final class MarktScreens {
    private MarktScreens() {}

    /** Neuer Stand vom Server. */
    static void receive(String json) {
        Views.View v;
        try {
            v = Views.GSON.fromJson(json, Views.View.class);
        } catch (RuntimeException e) {
            return;
        }
        if (v == null || v.screen == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (Screens.HANDBUCH.equals(v.screen)) {
            mc.setScreen(new HandbookScreen(v.guide));
            return;
        }
        if (mc.screen instanceof MarktScreen open && open.screenId().equals(v.screen) && open.sameContext(v)) {
            open.update(v);
            return;
        }
        MarktScreen s = switch (v.screen) {
            case Screens.MARKET -> new StallListScreen(v);
            case Screens.SHOP -> new ShopScreen(v);
            case Screens.BUYER -> new BuyerScreen(v);
            case Screens.LADEN -> new LadenScreen(v);
            case Screens.BOARD -> new BoardScreen(v);
            case Screens.ADMIN -> new AdminScreen(mc.screen instanceof AdminScreen ? null : mc.screen, v);
            case Screens.LOTTERY, Screens.ADVENT -> new ActivityScreen(v);
            default -> null;
        };
        if (s != null) mc.setScreen(s);
    }
}
