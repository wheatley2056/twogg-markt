package de.twogg.markt.core;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** UUID-Hilfen für gespeicherte Spieler-Schlüssel (Strings in {@code markt.json}). */
public final class Uuids {
    private Uuids() {}

    /** UUID aus einem gespeicherten Schlüssel, {@code null} wenn er kein gültiges Format hat. */
    public static UUID parse(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Erster Schlüssel eines Kontos, dessen Name (ohne Groß/klein) passt und der eine gültige UUID ist;
     * sonst {@code null}. Reihenfolge wie die der Map.
     */
    public static <T> UUID byName(Map<String, T> konten, Function<T, String> nameOf, String name) {
        for (Map.Entry<String, T> e : konten.entrySet()) {
            if (!nameOf.apply(e.getValue()).equalsIgnoreCase(name)) continue;
            UUID id = parse(e.getKey());
            if (id != null) return id;
        }
        return null;
    }
}
