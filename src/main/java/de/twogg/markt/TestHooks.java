package de.twogg.markt;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.Function;

/**
 * Alle Schalter, mit denen die Spieltests ({@code src/gametest}) das Verhalten ändern, an einer Stelle. Im Betrieb
 * setzt sie niemand; dann gelten die Werte aus {@link #reset()}. Tests rufen {@link #reset()} am Anfang auf, damit ein
 * vergessener Wert aus einem früheren Test nicht weiterwirkt.
 */
public final class TestHooks {
    private TestHooks() {}

    /** So tun, als hätte kein Client Brandts Reiter (alter Client → Chat-Menüs). */
    public static volatile boolean forceChat;
    /** Mindestabstand zwischen Aktionen aus (Tests schicken mehrere Aktionen im selben Tick). */
    public static volatile boolean noActionGap;
    /** Statt der Farmwelt antworten diese Funktionen ({@code null} = echte Farmwelt). */
    public static volatile Function<ServerPlayer, String> farmweltStatus, farmweltBuy;

    /** Alles wie im Betrieb. */
    public static void reset() {
        forceChat = false;
        noActionGap = false;
        farmweltStatus = null;
        farmweltBuy = null;
    }
}
