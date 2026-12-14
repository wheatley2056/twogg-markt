package de.twogg.markt.client;

import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.net.Payloads;
import de.twogg.kit.KitApps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;

public class TwoggMarktClient implements ClientModInitializer {
    /** Weihnachtsrot in der Toolbox. */
    private static final int ACCENT = 0xFFEE5A4F;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Payloads.View.TYPE, (p, ctx) -> MarktScreens.receive(p.json()));
        // seit 0.7.0: Erkennungszeichen – der Server zeigt Brandts Fenster mit Reitern statt der Chat-Menüs
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Caps.TYPE, (p, ctx) -> { });
        // Kachel in der TwoGG Toolbox: öffnet die Marktverwaltung (der Server prüft die Rechte)
        KitApps.register(new KitApps.App(TwoggMarkt.MODID, "Markt", ACCENT, false, AdminScreen::new,
                Identifier.fromNamespaceAndPath(TwoggMarkt.MODID, "icon.png"), true));
    }
}
