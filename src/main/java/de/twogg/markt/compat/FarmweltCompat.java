package de.twogg.markt.compat;

import de.twogg.markt.TwoggMarkt;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.function.Function;

/**
 * TwoGG Farmwelt per Reflection (optional, seit 0.7.0): Zusatzzeit bei Brandt kaufen. Erwartet in
 * {@code de.twogg.farmwelt.TimeShop} {@code public static String statusJson(ServerPlayer)} und
 * {@code public static String buyJson(ServerPlayer)}. Fehlt die Mod oder eine Methode, ist der Reiter „Farmwelt-Zeit“
 * leer („Farmwelt nicht verfügbar“) – es gibt keine Ausnahme.
 */
public final class FarmweltCompat {
    public static final String MODID = "twogg_farmwelt";
    private static boolean looked;
    private static Method status;
    private static Method buy;
    /** Nur für Tests: statt der Farmwelt antworten diese Funktionen ({@code null} = echte Farmwelt). */
    public static volatile Function<ServerPlayer, String> testStatus, testBuy;

    private FarmweltCompat() {}

    private static synchronized void lookup() {
        if (looked) return;
        looked = true;
        if (!FabricLoader.getInstance().isModLoaded(MODID)) return;
        try {
            Class<?> c = Class.forName("de.twogg.farmwelt.TimeShop");
            status = c.getMethod("statusJson", ServerPlayer.class);
            buy = c.getMethod("buyJson", ServerPlayer.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            status = buy = null;
            TwoggMarkt.LOGGER.warn("Markt: TwoGG Farmwelt geladen, aber ohne Zeitkauf-Schnittstelle ({}) – Reiter „Farmwelt-Zeit“ bleibt leer", e.toString());
        }
    }

    /** Farmwelt mit Zeitkauf-Schnittstelle geladen? */
    public static boolean available() {
        lookup();
        return status != null && buy != null;
    }

    /** Ist die Farmwelt überhaupt geladen (für den Chat-Weg alter Clients)? */
    public static boolean loaded() {
        return FabricLoader.getInstance().isModLoaded(MODID);
    }

    /** Stand als JSON oder {@code null}. */
    public static String status(ServerPlayer p) {
        if (testStatus != null) return testStatus.apply(p);
        return call(status, p);
    }

    /** Kaufen; Ergebnis als JSON oder {@code null}. */
    public static String buy(ServerPlayer p) {
        if (testBuy != null) return testBuy.apply(p);
        return call(buy, p);
    }

    private static String call(Method m, ServerPlayer p) {
        if (!available() || m == null) return null;
        try {
            Object r = m.invoke(null, p);
            return r instanceof String s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            TwoggMarkt.LOGGER.warn("Markt: Farmwelt-Zeitkauf ({}) fehlgeschlagen: {}", m.getName(), e.toString());
            return null;
        }
    }
}
