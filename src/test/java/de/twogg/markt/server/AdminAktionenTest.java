package de.twogg.markt.server;

import de.twogg.markt.core.MarktConfig;
import de.twogg.markt.core.MarktData;
import de.twogg.markt.core.MarktDefaults;
import de.twogg.markt.core.MarktEvent;
import de.twogg.markt.core.Plot;
import de.twogg.markt.net.Views;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link AdminAktionen}: Stand-Einstellungen der Marktleitung (Grenzen, Kürzen, Meldungen) und die Absagen bei
 * unbekannten Zielen. Nur Aktionen ohne Spieler, Welt und Speichern der Config.
 */
class AdminAktionenTest {
    private MarktData d;
    private MarktConfig c;

    @BeforeEach
    void stand() {
        // eigene Objekte statt der globalen aus MarktRuntime: kein Test hinterlässt Spuren für den nächsten
        d = new MarktData();
        c = MarktDefaults.defaults();
        d.sanitize();
        Plot p = new Plot();
        p.id = "testbude";
        p.name = "Testbude";
        d.plots.put(p.id, p);
    }

    private static Views.Action act(String a) {
        Views.Action x = Views.Action.of(a);
        x.plot = "testbude";
        return x;
    }

    private String stand(Views.Action act) {
        return AdminAktionen.stand(null, act, act.a, d, c);
    }

    private static String fehler(Runnable r) {
        return assertThrows(IllegalArgumentException.class, r::run).getMessage();
    }

    @Test
    void eventStartWaehrendGeoeffnetIstFehler() {
        // Die Absage kommt als Fehler (rot), nicht als Erfolgsmeldung; die Laufzeit bleibt unberührt
        d.event.phase = MarktEvent.Phase.OPEN;
        d.event.phaseUntil = 1234;
        Views.Action start = Views.Action.of("event_start");
        assertEquals("Der Markt ist schon geöffnet.", fehler(() -> AdminAktionen.event(null, start, start.a, d, c)));
        assertEquals(1234, d.event.phaseUntil);
        d.event.phase = MarktEvent.Phase.OPENING;
        assertEquals("Der Markt ist schon geöffnet.", fehler(() -> AdminAktionen.event(null, start, start.a, d, c)));
    }

    @Test
    void preiseUndLaufzeit() {
        Views.Action rent = act("plot_rent");
        rent.value = -1;
        assertEquals("Preis darf nicht negativ sein.", fehler(() -> stand(rent)));
        rent.value = 12.5;
        assertEquals("Miete „Testbude“: " + AdminService.euro(12.5) + " pro " + c.stalls.periodName + ".", stand(rent));
        assertEquals(12.5, d.plots.get("testbude").rentPrice);

        Views.Action periods = act("plot_periods");
        periods.count = 1000;
        stand(periods);
        assertEquals(365, d.plots.get("testbude").maxPeriods);
        periods.count = 0;
        stand(periods);
        assertEquals(1, d.plots.get("testbude").maxPeriods);
    }

    @Test
    void artNameBeschreibung() {
        Views.Action mode = act("plot_mode");
        mode.text = "buy";
        assertEquals("„Testbude“: nur Kauf.", stand(mode));
        mode.text = "verschenken";
        assertEquals("Unbekannte Art.", fehler(() -> stand(mode)));

        Views.Action note = act("plot_note");
        note.text = "  " + "x".repeat(80) + "  ";
        assertEquals("Beschreibung gespeichert.", stand(note));
        assertEquals(60, d.plots.get("testbude").note.length());

        Views.Action name = act("plot_name");
        name.text = " ";
        assertEquals("Name eingeben.", fehler(() -> stand(name)));
        name.text = "  Lebkuchen und Glühwein am Eingang zur Eisbahn ";
        stand(name);
        assertEquals("Lebkuchen und Glühwein am Eingan", d.plots.get("testbude").name);
    }

    @Test
    void unbekannteZiele() {
        Views.Action extend = act("plot_extend");
        assertEquals("Nur vermietete Stände.", fehler(() -> stand(extend)));
        Views.Action ohne = act("plot_rent");
        ohne.plot = "gibtsnicht";
        assertEquals("Diesen Stand gibt es nicht.", fehler(() -> stand(ohne)));
        Views.Action zone = act("zone_delete");
        zone.id = "gibtsnicht";
        assertEquals("Diese Zone gibt es nicht.", fehler(() -> AdminAktionen.auswahl(null, zone, zone.a, d, c)));
        Views.Action job = act("job_remove");
        assertEquals("Diesen Auftrag gibt es nicht.", fehler(() -> AdminAktionen.ankauf(null, job, job.a, d, c)));
        Views.Action buyer = act("buyer_edit");
        buyer.id = "minecraft:gibtsnicht";
        assertEquals("Unbekannter Ankaufsposten.", fehler(() -> AdminAktionen.ankauf(null, buyer, buyer.a, d, c)));
        Views.Action door = act("advent_default");
        door.count = 25;
        assertEquals("Türchen 1 bis 24 (0 = alle).", fehler(() -> AdminAktionen.advent(null, door, door.a, d, c)));
    }

    @Test
    void gelaendeEntfernen() {
        Views.Action clear = act("area_clear");
        assertEquals("Marktgelände entfernt – Musik und Stimmung gelten jetzt überall.", AdminAktionen.event(null, clear, clear.a, d, c));
        assertNull(d.area);
    }
}
