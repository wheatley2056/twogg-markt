package de.twogg.markt;

import de.twogg.markt.content.ModContent;
import de.twogg.markt.content.guide.GuideBook;
import de.twogg.markt.net.Payloads;
import de.twogg.markt.net.Screens;
import de.twogg.markt.net.Views;
import de.twogg.markt.server.ActivityService;
import de.twogg.markt.server.AdminService;
import de.twogg.markt.server.BoardService;
import de.twogg.markt.server.BuyerService;
import de.twogg.markt.server.GuideService;
import de.twogg.markt.server.Holograms;
import de.twogg.markt.server.LadenService;
import de.twogg.markt.server.MarktCommands;
import de.twogg.markt.server.Protection;
import de.twogg.markt.server.Sessions;
import de.twogg.markt.server.ShopService;
import de.twogg.markt.server.StallService;
import de.twogg.markt.server.TierheimTiere;
import de.twogg.markt.server.Verbindungen;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * TwoGG Markt – Weihnachtsmarkt für Winterland: Admins zeichnen Stände ein, Spieler mieten oder kaufen sie und
 * verkaufen an ihrer Theke. Dazu Nebenverdienste: Ankauf, Auftragsbrett und Räumdienst. Geld über TwoGG Economy.
 */
public class TwoggMarkt implements ModInitializer {
    public static final String MODID = "twogg_markt";
    public static final Logger LOGGER = LoggerFactory.getLogger("TwoGG Markt");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }

    @Override
    public void onInitialize() {
        ModContent.init();
        GuideBook.init(GuideService::open);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.View.TYPE, Payloads.View.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.Caps.TYPE, Payloads.Caps.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Payloads.Action.TYPE, Payloads.Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Payloads.Action.TYPE, (p, ctx) -> handle(ctx.player(), p.json()));
        Protection.register();
        TierheimTiere.register();
        Holograms.register();

        ServerLifecycleEvents.SERVER_STARTED.register(MarktRuntime::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> MarktRuntime.stop());
        ServerLifecycleEvents.AFTER_SAVE.register((s, flush, force) -> MarktRuntime.save());
        ServerTickEvents.END_SERVER_TICK.register(s -> MarktRuntime.tick());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
            if (MarktRuntime.running()) Verbindungen.join(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> Verbindungen.leave(handler.getPlayer().getUUID()));
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> MarktCommands.register(d));
        LOGGER.info("TwoGG Markt geladen");
    }

    private static void handle(ServerPlayer player, String json) {
        Views.Action act;
        try {
            act = Views.GSON.fromJson(json, Views.Action.class);
        } catch (RuntimeException e) {
            return;
        }
        // Pakete kommen vom Client: fehlende Felder dürfen keine Ausnahme im Netzwerk-Handler auslösen
        if (act == null || act.a == null || act.screen == null || !MarktRuntime.running()) return;
        dispatch(player, act);
    }

    /**
     * Eine Aktion an ihren Dienst geben. Bezahlte Aktionen ({@link Sessions#throttled}) höchstens alle 120 ms je
     * Spieler – zu schnelle werden ohne neue Ansicht verworfen. Öffentlich für Spieltests.
     */
    public static void dispatch(ServerPlayer player, Views.Action act) {
        if (Sessions.throttled(act.screen, act.a) && Sessions.actionTooSoon(player)) return;
        try {
            switch (act.screen) {
                case Screens.MARKET -> StallService.handle(player, act);
                case Screens.SHOP -> ShopService.handle(player, act);
                case Screens.BUYER -> BuyerService.handle(player, act);
                case Screens.LADEN -> LadenService.handle(player, act);
                case Screens.BOARD -> BoardService.handle(player, act);
                case Screens.ADMIN -> AdminService.handle(player, act);
                case Screens.LOTTERY, Screens.ADVENT -> ActivityService.handle(player, act);
                default -> { }
            }
        } catch (RuntimeException e) {
            LOGGER.error("Markt-Aktion {} von {} fehlgeschlagen", act.a, player.getGameProfile().name(), e);
        }
    }
}
