package de.twogg.markt.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.compat.FarmweltCompat;
import de.twogg.markt.core.Laden;
import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.net.Payloads;
import de.twogg.markt.net.Views;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Brandts Fenster (seit 0.7.0): Der Laden von Brandts Lager bekommt die Reiter „Werkstatt“, „Farmwelt-Zeit“ und
 * „Tierheim“. Der Server hängt sie als {@link Views.Brandt} an die gewohnte Laden-Ansicht und nimmt die Aktionen
 * {@code repair}, {@code pickup}, {@code zeit_buy} und {@code pet_buy} an. Alles wird hier und in den Diensten neu
 * geprüft – der Client schickt nur Wünsche.
 * <p>
 * Clients vor 0.7.0 kennen die Reiter nicht: Sie erkennt der Server daran, dass sie keinen Empfänger für
 * {@link Payloads.Caps} anmelden, und zeigt ihnen weiter die Chat-Menüs.
 */
public final class BrandtService {
    private BrandtService() {}

    public static final String WERKSTATT = "werkstatt";
    public static final String ZEIT = "zeit";
    public static final String TIERHEIM = "tierheim";

    /** Nur für Tests: so tun, als hätte kein Client die Reiter (alter Client → Chat-Menüs). */
    public static volatile boolean forceChat;

    /** Gegen Doppelklicks beim Tierkauf und Zeitkauf (ms je Spieler). */
    private static final Map<UUID, Long> LAST_BUY = new HashMap<>();

    /** Kann der Client Brandts Fenster mit Reitern zeigen (Markt-Client ab 0.7.0)? */
    public static boolean hasWindow(ServerPlayer p) {
        return !forceChat && MarktRuntime.running() && ServerPlayNetworking.canSend(p, Payloads.Caps.TYPE)
                && ServerPlayNetworking.canSend(p, Payloads.View.TYPE);
    }

    /** Brandts Laden, wenn er da und geöffnet ist, sonst {@code null}. */
    static Laden lager() {
        MarktConfig.Lager c = MarktRuntime.config().lager;
        if (c == null || !c.enabled) return null;
        Laden l = MarktRuntime.data().laeden.get(c.laden);
        return l == null || !l.open ? null : l;
    }

    /**
     * Brandts Fenster direkt auf einem Reiter öffnen ({@code markt werkstatt|zeit|tierheim oeffnen}).
     *
     * @return {@code false}, wenn es nicht geht (alter Client, Lager aus oder geschlossen) – dann gilt der Chat-Weg
     */
    public static boolean open(ServerPlayer p, String page) {
        if (!hasWindow(p)) return false;
        Laden l = lager();
        if (l == null) return false;
        return LadenService.open(p, l.id, page) == null;
    }

    public static void forget(UUID id) {
        LAST_BUY.remove(id);
    }

    // ------------------------------------------------------------------ Ansicht

    /** Zusatzreiter für die Laden-Ansicht. */
    static Views.Brandt info(ServerPlayer p) {
        Views.Brandt b = new Views.Brandt();
        if (WerkstattService.enabled()) b.werkstatt = WerkstattService.info(p);
        b.zeit = zeit(p);
        if (TierheimService.enabled()) b.tierheim = TierheimService.info(p);
        return b;
    }

    /** Stand der Farmwelt-Zeit; ohne Farmwelt {@code available = false}. */
    static Views.ZeitInfo zeit(ServerPlayer p) {
        String json = FarmweltCompat.status(p);
        if (json != null) {
            try {
                Views.ZeitInfo z = Views.GSON.fromJson(json, Views.ZeitInfo.class);
                if (z != null) {
                    z.available = true;
                    if (z.priceText == null) z.priceText = "";
                    return z;
                }
            } catch (RuntimeException e) {
                TwoggMarkt.LOGGER.warn("Markt: Antwort der Farmwelt nicht lesbar: {}", e.toString());
            }
        }
        return new Views.ZeitInfo();
    }

    // ------------------------------------------------------------------ Aktionen

    /**
     * Aktion aus einem Zusatzreiter (nur in Brandts Laden). @return {@code true}, wenn sie hierher gehörte (die
     * Ansicht ist dann schon neu verschickt)
     */
    static boolean handle(ServerPlayer p, Laden l, Views.Action act) {
        switch (act.a) {
            case "repair" -> {
                Reply.Window out = WerkstattService.window(p);
                WerkstattService.Mode mode = switch (act.name == null ? "" : act.name) {
                    case "marke" -> WerkstattService.Mode.MARKE;
                    case "bar" -> WerkstattService.Mode.BAR;
                    default -> WerkstattService.Mode.KONTO;
                };
                if (act.text == null || act.text.isBlank()) out.fail("Such dir erst ein Teil aus.");
                else WerkstattService.submit(p, act.count, mode, act.text, out, false);
                LadenService.send(p, l, out.message, out.error, "");
            }
            case "pickup" -> {
                Reply.Window out = WerkstattService.window(p);
                WerkstattService.pickup(p, out);
                LadenService.send(p, l, out.message, out.error, "");
            }
            case "pet_buy" -> {
                Reply.Window out = TierheimService.window(p);
                if (tooFast(p)) out.fail("Einen Moment – Brandt holt das Tier schon.");
                else if (!TierheimService.enabled()) out.fail("Das Tierheim ist gerade geschlossen.");
                else TierheimService.buyFromWindow(p, act.id, act.text, act.name, act.cash ? TierheimService.Mode.BAR : TierheimService.Mode.KONTO, out);
                LadenService.send(p, l, out.message, out.error, "");
            }
            case "zeit_buy" -> {
                String msg;
                boolean error;
                if (tooFast(p)) {
                    msg = "Einen Moment …";
                    error = true;
                } else {
                    String json = FarmweltCompat.buy(p);
                    if (json == null) {
                        msg = "Farmwelt nicht verfügbar.";
                        error = true;
                    } else {
                        String[] r = buyResult(json);
                        msg = r[0];
                        error = r[1] != null;
                        if (!error && !msg.isBlank()) p.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.GREEN));
                    }
                }
                LadenService.send(p, l, msg, error, "");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** {"ok":bool,"message":string,…} → {Meldung, null = ok}. */
    static String[] buyResult(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            boolean ok = o.has("ok") && o.get("ok").getAsBoolean();
            String m = o.has("message") && !o.get("message").isJsonNull() ? o.get("message").getAsString() : "";
            if (m.isBlank()) m = ok ? "Gekauft." : "Das hat nicht geklappt.";
            return new String[]{m, ok ? null : "x"};
        } catch (RuntimeException e) {
            return new String[]{"Antwort der Farmwelt nicht lesbar.", "x"};
        }
    }

    private static boolean tooFast(ServerPlayer p) {
        long now = System.currentTimeMillis();
        Long last = LAST_BUY.get(p.getUUID());
        if (last != null && now - last >= 0 && now - last < 1000) return true;
        LAST_BUY.put(p.getUUID(), now);
        return false;
    }
}
