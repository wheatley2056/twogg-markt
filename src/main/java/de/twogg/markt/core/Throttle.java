package de.twogg.markt.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Mindestabstand zwischen zwei Aktionen eines Spielers (seit 0.7.0.s1): Kaufen, Verkaufen, Liefern, Aushängen, Kasse
 * leeren. Gegen Klick-Makros und Paketfluten, die in einem Tick viele Käufe/Verkäufe abwickeln. Eine verworfene Aktion
 * verschiebt das Fenster nicht – nach {@link #gapMs} geht die nächste wieder durch.
 */
public final class Throttle {
    private final Map<Object, Long> last = new HashMap<>();
    /** Mindestabstand in ms; ≤ 0 = aus. */
    public volatile long gapMs;

    public Throttle(long gapMs) {
        this.gapMs = gapMs;
    }

    /** @return {@code true} = zu schnell, Aktion verwerfen; sonst wird {@code now} als letzte Aktion gemerkt */
    public synchronized boolean tooSoon(Object key, long now) {
        if (gapMs <= 0) return false;
        Long prev = last.get(key);
        if (prev != null && now - prev >= 0 && now - prev < gapMs) return true;
        last.put(key, now);
        return false;
    }

    public synchronized void forget(Object key) {
        last.remove(key);
    }
}
