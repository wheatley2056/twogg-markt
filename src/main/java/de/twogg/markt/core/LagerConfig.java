package de.twogg.markt.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Brandts Lager (seit 0.6.0): Der Laden {@link #laden} (Storyteller-NPC Brandt öffnet ihn mit
 * {@code markt laden oeffnen materiallager {player}}) führt genau diese Waren – kein unbegrenzter Vorrat. Beim Start und
 * bei {@code /markt reload} wird der Laden mit dieser Liste abgeglichen (Bestände bleiben erhalten).
 */
public final class LagerConfig {
    public boolean enabled = true;
    /** ID des Ladens in den Weltdaten ({@code laeden}). */
    public String laden = "materiallager";
    /** Fenstertitel; leer = Name des Ladens bleibt. */
    public String name = "Materiallager";
    public String subtitle = "Brandts Lager";
    /** Nachschub: Wochentag (MONDAY … SUNDAY), Uhrzeit hh:mm und Zeitzone. Füllt bis zum Wochenbestand auf. */
    public String restockDay = "SUNDAY";
    public String restockTime = "06:00";
    public String zone = "Europe/Berlin";
    /** Überschuss (von Spielern über den Wochenbestand verkauft) beim Nachschub mitnehmen; Standard: bleibt liegen. */
    public boolean trimSurplus = false;
    /** Rückkauf = Verkaufspreis × spread (höchstens 0,95). Einzelne Waren können eigene Werte haben ({@link LagerItem#spread}). */
    public double spread = 0.6;
    /**
     * Seit 0.7.0.s1: Brandt kauft eine Ware nur an, bis ihr Bestand wieder beim Wochenbestand ({@code weekly}) steht –
     * nicht mehr bis zum Lagerplatz. Kaufen Spieler bei Brandt, sinkt der Bestand, und Spieler füllen ihn per Verkauf
     * höchstens wieder bis zum Wochenbestand auf. {@code false} = bis zum Lagerplatz (Verhalten bis 0.7.0).
     */
    public boolean buybackToTarget = true;
    /** Lagerplatz = Wochenbestand × capacityFactor, wenn eine Ware keinen eigenen {@code capacity} hat. */
    public double capacityFactor = 2.0;
    public List<LagerItem> items = new ArrayList<>();
}
