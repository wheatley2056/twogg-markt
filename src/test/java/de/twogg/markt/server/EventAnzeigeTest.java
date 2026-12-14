package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.core.MarktEvent;
import de.twogg.markt.net.Views;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link EventAnzeige}: Bestenlisten je Kategorie, sortiert, mit Namen aus der Statistik und passender Einheit. */
class EventAnzeigeTest {
    @AfterEach
    void leeren() {
        MarktRuntime.data().event.stats.clear();
    }

    private static MarktEvent.Stats stats(String name, long sales, long jobs, long snow) {
        MarktEvent.Stats s = new MarktEvent.Stats();
        s.name = name;
        s.sales = sales;
        s.jobs = jobs;
        s.snow = snow;
        return s;
    }

    @Test
    void bestenlisten() {
        MarktRuntime.data().sanitize();
        var stats = MarktRuntime.data().event.stats;
        stats.put("00000000-0000-0000-0000-00000000000a", stats("Anna", 120, 3, 0));
        stats.put("00000000-0000-0000-0000-00000000000b", stats("Ben", 50, 1, 40));
        Map<String, List<String>> boards = EventAnzeige.boards(3).stream().collect(Collectors.toMap(b -> b.title, b -> b.lines));
        List<String> umsatz = boards.get("Bester Umsatz");
        assertEquals(2, umsatz.size());
        assertTrue(umsatz.get(0).startsWith("1. Anna – ") && umsatz.get(1).startsWith("2. Ben – "), umsatz.toString());
        assertEquals("1. Anna – 3 Aufträge", boards.get("Fleißigste Helfer").get(0));
        assertEquals("2. Ben – 1 Auftrag", boards.get("Fleißigste Helfer").get(1));
        assertEquals("1. Ben – 40 Blöcke", boards.get("Räumdienst").get(0));
        assertTrue(boards.containsKey("Geschenkesuche"));
        for (Views.Board b : EventAnzeige.boards(1)) assertTrue(b.lines.size() <= 1, b.title);
    }
}
