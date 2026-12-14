package de.twogg.markt.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TestHooks;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.compat.FarmweltCompat;
import de.twogg.markt.core.Laden;
import de.twogg.markt.core.LagerConfig;
import de.twogg.markt.core.Throttle;
import de.twogg.markt.net.Payloads;
import de.twogg.markt.net.Views;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Brandts Fenster: Der Laden von Brandts Lager bekommt die Reiter „Werkstatt“, „Farmwelt-Zeit“ und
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

    /** Gegen Doppelklicks beim Tierkauf und Zeitkauf (1 s je Spieler). */
    private static final Throttle BUYS = new Throttle(1000);

    /** Kann der Client Brandts Fenster mit Reitern zeigen (Markt-Client ab 0.7.0)? */
    public static boolean hasWindow(ServerPlayer p) {
        return !TestHooks.forceChat && MarktRuntime.running() && ServerPlayNetworking.canSend(p, Payloads.Caps.TYPE)
                && ServerPlayNetworking.canSend(p, Payloads.View.TYPE);
    }

    /** Brandts Laden, wenn er da und geöffnet ist, sonst {@code null}. */
    static Laden lager() {
        LagerConfig c = MarktRuntime.config().lager;
        if (c == null || !c.enabled) return null;
        Laden l = MarktRuntime.data().laeden.get(c.laden);
        return l == null || !l.open ? null : l;
    }

    /**
     * Brandts Fenster direkt auf einem Reiter öffnen ({@code markt werkstatt|zeit|tierheim oeffnen}), wenn es geht.
     * Anders als die {@code open}-Methoden der Dienste kein Fehlerfall: {@code false} heißt nur „kein Fenster möglich“
     * (alter Client, Lager aus oder geschlossen), der Aufrufer nimmt dann den Chat-Weg.
     *
     * @return {@code true}, wenn das Fenster offen ist
     */
    public static boolean openWindow(ServerPlayer p, String page) {
        if (!hasWindow(p)) return false;
        Laden l = lager();
        if (l == null) return false;
        return LadenService.open(p, l.id, page) == null;
    }

    public static void forget(UUID id) {
        BUYS.forget(id);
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
                Reply.Window out = WerkstattService.NPC.window(p);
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
                Reply.Window out = WerkstattService.NPC.window(p);
                WerkstattService.pickup(p, out);
                LadenService.send(p, l, out.message, out.error, "");
            }
            case "pet_buy" -> {
                Reply.Window out = TierheimService.NPC.window(p);
                if (tooFast(p)) out.fail("Einen Moment – Brandt holt das Tier schon.");
                else if (!TierheimService.enabled()) out.fail("Das Tierheim ist gerade geschlossen.");
                else TierheimService.buyFromWindow(p, act.id, act.text, act.name, act.cash ? TierheimService.Mode.BAR : TierheimService.Mode.KONTO, out);
                LadenService.send(p, l, out.message, out.error, "");
            }
            case "zeit_buy" -> {
                Result r;
                if (tooFast(p)) r = Result.fail("Einen Moment …");
                else {
                    String json = FarmweltCompat.buy(p);
                    // Erfolgszeilen im Chat schickt die Farmwelt selbst (buyJson), hier nur die Meldung im Fenster
                    r = json == null ? Result.fail("Farmwelt nicht verfügbar.") : buyResult(json);
                }
                LadenService.send(p, l, r.msg(), r.error(), "");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Antwort der Farmwelt {@code {"ok":bool,"message":string,…}} als Meldung fürs Fenster. */
    static Result buyResult(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            boolean ok = o.has("ok") && o.get("ok").getAsBoolean();
            String m = o.has("message") && !o.get("message").isJsonNull() ? o.get("message").getAsString() : "";
            if (m.isBlank()) m = ok ? "Gekauft." : "Das hat nicht geklappt.";
            return ok ? Result.ok(m) : Result.fail(m);
        } catch (RuntimeException e) {
            return Result.fail("Antwort der Farmwelt nicht lesbar.");
        }
    }

    private static boolean tooFast(ServerPlayer p) {
        return BUYS.tooSoon(p.getUUID(), System.currentTimeMillis());
    }
}
