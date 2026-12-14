# Changelog: TwoGG Markt



## 0.7.2+26.1.2 – 14.12.2026 – Absage rot, Speichern nach jeder Zahlung, Takt für Lose, Admin-Log, Wochentage

Mit Client-Update (keine `.s`-Kennung): Die Markt-Fenster wurden aufgeräumt (Verteiler in `MarktScreens`,
`MarketScreen` heißt jetzt `StallListScreen`), der Kit-Updater verteilt 0.7.2 auch an die Clients. Pakete unverändert.

- **Markt öffnen:** Läuft der Markt schon, meldet „Markt öffnen“ im Admin-Fenster das jetzt als Fehler (rot) statt
  als Erfolg.
- **Speichern nach jeder Zahlung:** Jede Abbuchung über den Markt (`Pay.charge`) merkt das Speichern am Ende des Ticks
  vor – auch Miete, Standkauf, Theke, Aufträge, Werkstatt und Tierheim, nicht nur Lose und Standeinkäufe.
- **Nicht so schnell auch für Lose und Reparaturen:** Der Mindestabstand von 120 ms je Spieler wird zentral beim
  Verteilen der Pakete geprüft und gilt jetzt auch für Loskäufe und Reparaturaufträge bei Brandt.
- **Protokoll für Admin-Befehle:** Ändernde `/markt laden …`- und Brandt-Befehle der Marktleitung schreiben eine Zeile
  ins Server-Log (wer, was); keine Meldung an andere Ops.
- **Wochentage:** Ein Parser für alle Tage in der Config: englisch (`SUNDAY`, `sun`) und deutsch (`Sonntag`, `So`),
  Groß-/Kleinschreibung egal; Unbekanntes fällt wie bisher auf den jeweiligen Standard zurück. `SUNDAY` in der Live-Config
  gilt unverändert.

## 0.7.1+26.1.2.s1 – 03.12.2026 – Standgrenze, Mietablauf, Erstattung und Bestenliste abgesichert (nur Server)

Reines Server-Update (Kennung `.s1`): Die Clients behalten 0.7.0, der Kit-Updater bietet kein Client-Update an. Keine
Änderung an Paketen oder Ansichten – nur andere Werte in vorhandenen Feldern.

- **Standgrenze:** Eine Truhe direkt neben einer Truhe eines fremden Stands lässt sich nicht mehr aufstellen (sie
  verband sich zur Doppeltruhe, die äußere Hälfte öffnete die Ware im Stand). Vorhandene Doppeltruhen über die Grenze
  öffnet von außen nur, wer im Stand bauen darf. Trichter außerhalb eines Stands und Trichterloren saugen nichts mehr
  aus Kisten im Stand (auch nicht über die äußere Hälfte einer Doppeltruhe); Trichter im eigenen Stand gehen weiter.
  Dafür ein schlanker Mixin auf `HopperBlockEntity.suckInItems`.
- **Mietablauf:** Die Warnung vor Ablauf (1 Stunde / 10 Minuten) gilt erst als gesendet, wenn der Mieter online ist;
  offline wird sie beim Login nachgeholt. Wird ein Stand frei (Ablauf, Kündigung, Zurückgeben, Räumung, Löschen, auch
  bei Neuvergabe eines gerade abgelaufenen Stands), kommt die Ware aus allen Kisten ins **Abholfach** des Altbesitzers
  (Auftragsbrett oder Losbude) – vorher bekam sie der Nachmieter. Zurücksetzen leert jetzt immer alle Kisten, auch
  wenn sie schon im Leerzustand stehen; bei einem vergebenen Stand kommt die Ware vorher ins Abholfach.
- **Erstattung beim Kündigen:** gerechnet mit dem tatsächlich gezahlten Betrag und der beim Buchen gültigen
  Zeitraumlänge (neue Felder `rentPaid`, `rentMs`, `rentPeriodMs` im Stand), anteilig nach Restzeit, nur ganze, nicht
  angefangene Zeiträume, höchstens das Gezahlte. Vorher rechnete sie mit aktuellem Zeitraum und zuletzt gezahltem
  Preis: Kürzte ein Admin den Zeitraum oder verlängerte jemand nach einer Preiserhöhung, entstand Geld aus dem Nichts.
  Laufende Mieten aus älteren Weltdaten werden beim ersten Start einmal konservativ umgerechnet.
- **Große Items in Fenstern:** Theke (Angebote, Hand) und Losbude (Hand, Adventstürchen) schicken eine gekürzte Vorschau
  ohne Behälter-, Bündel- und Buchinhalt (`Stacks.preview`). Eine Shulkerkiste voller beschriebener Bücher sprengte das
  Ansichtspaket und warf den Spieler vom Server. Zusätzlich prüft der Server jede Ansicht vor dem Senden auf die
  Paketgrenze (zu groß: nicht senden, Meldung, Log).
- **Bester Umsatz:** Die Käufe eines Käufers bei einem Verkäufer zählen je Eventtag zusammen höchstens bis
  `event.saleCapPerPair` (neu, Standard 20 WLC); vorher zählte der erste Kauf mit vollem Betrag.
- **Räumdienst-Bestenliste:** zählt nur Schneeschichten (keine Schneeblöcke, die sich mit Kolben verschieben lassen) und
  nur, solange der Räumdienst an dem Tag noch zahlt. Bezahlt wird wie bisher.
- **Speichern nach Abbuchung:** Kauf an der Theke und Aushängen eines Auftrags speichern sofort (`saveSoon`), wie die
  Lose – nach einem Absturz fehlen sonst Kasse bzw. hinterlegte Belohnung.
- **Einstellungen:** `event.saleCapPerPair` wird in vorhandenen Dateien ergänzt (Kopie `markt.json.vor-0.7.1.s1`),
  alle anderen Werte bleiben, wie sie sind. Keine Versionsumstellung.
- Tests: Einheitentests (Erstattung nach gezahltem Betrag bei Admin-Änderungen, Umrechnung alter Weltdaten,
  Umsatz-Deckel, Ergänzung der Einstellungen ohne Wertänderung), Spieltests (Truhe an der Grenze, Doppeltruhe öffnen,
  Trichter/Trichterlore unter Standkisten, Trichter im eigenen Stand, Warnung offline/Login, Ware ins Abholfach bei Ablauf
  und Neuvergabe, Zurücksetzen leert gleiche Kisten, Bücher-Shulker an der Theke, Bestenliste Schnee und Umsatz).

## 0.7.0+26.1.2.s1 – 01.12.2026 – Lücken in Brandts Lager, Ständen und Bestenliste geschlossen (nur Server)

Reines Server-Update (Kennung `.s1`): Die Clients behalten 0.7.0, der Kit-Updater bietet kein Client-Update an. Keine
Änderung an Paketen oder Ansichten – nur andere Werte und Texte in vorhandenen Feldern.

- **Brandt kauft nur bis zum Wochenbestand zurück** (`lager.buybackToTarget`, Standard an): Vorher nahm er alles bis
  zum Lagerplatz (doppelter Wochenbestand) an, Spieler füllten diesen Platz mit Gratis-Ware (Farmwelt-Bücher, Holz,
  Erze). Jetzt füllen Verkäufe nur auf, was vorher bei Brandt gekauft wurde; „noch Platz für n“ und „Lager voll“ im
  Fenster rechnen mit dem Wochenbestand. Andere Läden: wie bisher bis zum Lagerplatz.
- **Ankauf je Ware** (`lager.items[].spread`): `-1` (Standard) = `lager.spread`, `0` = Brandt kauft die Ware nicht an
  (Zeile unter „Verkaufen“ fehlt, Verkauf wird abgelehnt), sonst eigener Faktor. Gilt im Fenster, beim Verkauf und in
  `/markt laden info`.
- **Einmalige Umstellung** der Einstellungen (`configVersion` 2 → 3, Kopie `markt.json.vor-0.7.0.s1`): Verzauberungsbücher
  ohne eigenen `spread` bekommen `spread: 0` (nur Verkauf). `lager.spread`, eigene `capacity`-Werte und alles andere
  bleiben.
- **Standkasse:** Wer einen Stand mietet oder kauft, dessen Miete gerade abgelaufen ist (vor dem Ablauf-Takt), erbte
  bisher die Kasse des Vormieters. Jetzt geht sie zuerst an den Vormieter (offline: beim nächsten Login); eine Kasse
  ohne Besitzer wird geleert und geloggt. Gilt auch für `/markt stand vergeben`.
- **Kein Platz im Inventar:** Laden und Verkaufstheke verkaufen nur, was ins Inventar passt („Nicht genug Platz im
  Inventar.“ bzw. „Mehr passt nicht ins Inventar.“), und buchen nur dafür ab. Belegt Wechselgeld beim Barzahlen den
  Platz, geht der Betrag aufs Konto zurück. Nichts fällt mehr bezahlt vor die Füße.
- **Mindestabstand:** Kaufen, Verkaufen, Liefern, Aushängen, Abholen, Kasse leeren, Mieten/Kaufen eines Stands höchstens
  alle 120 ms je Spieler; zu schnelle Klicks werden mit „Nicht so schnell – einen Moment.“ über der Hotbar verworfen.
- **Faire Bestenliste:** „Bester Umsatz“ zählt je Käufer und Verkäufer höchstens einen Kauf pro Eventtag.
  „Fleißigste Helfer“ zählt Aufträge erst ab 1 WLC Belohnung, nie den eigenen, und je Auftraggeber und Lieferant
  höchstens einen Spielerauftrag pro Eventtag. Bezahlt wird weiter alles wie bisher.
- Tests: Einheitentests (Ankauf bis zum Soll, Ankauf je Ware, Umstellung nur für Bücher ohne `spread`, Mindestabstand,
  Inventarplatz, Bestenliste), Spieltests (Brandt nimmt über dem Wochenbestand nichts an, Bücher kaufen ja / verkaufen
  nein, volles Inventar kauft und zahlt nichts, alte Standkasse geht an den Vormieter).
- **Amboss-Bücher:** Brandt kauft am Amboss kombinierte Bücher (z. B. zwei Haltbarkeit II → III) an. Die
  Reparaturkosten (`minecraft:repair_cost`) zählen beim Ankauf nicht mehr als „andere Ware“ (`Inv.sameIgnoringRepairCost`,
  Spieltest in `MarktClientTest`). Live-Meldung 01.12.

## 0.7.0+26.1.2 – 30.11.2026 – Brandts Fenster: Werkstatt, Farmwelt-Zeit, Tierheim

**Client-Update** (keine `.sN`-Kennung): Der TwoGG-Kit-Updater verteilt die neue Markt-Version beim Betreten des
Servers automatisch an alle Clients. Wer noch 0.6.1 hat, kann trotzdem spielen (siehe „Ältere Clients“).

- **Brandts Fenster mit fünf Reitern:** Brandts Laden zeigt jetzt **Kaufen | Verkaufen | Werkstatt | Farmwelt-Zeit |
  Tierheim** (nur Brandts Lager, nicht andere Läden). Die verwirrenden Chat-Menüs entfallen; im Chat stehen nur noch kurze
  Meldungen (Auftrag fertig, Haustier gestorben, erledigte Käufe). Die Befehle öffnen das Fenster direkt auf dem Reiter:
  `markt werkstatt oeffnen {player}`, `markt tierheim oeffnen {player}` und **neu** `markt zeit oeffnen {player}`
  (OP 2/Konsole, für Brandts Dialog „Reparatur“, „Ein Haustier“, „Mehr Zeit draußen“); alle merken sich „bei Brandt“
  wie bisher. `markt laden oeffnen materiallager {player}` startet auf „Kaufen“.
- **Werkstatt im Fenster:** alle beschädigten Teile aus dem ganzen Inventar (nicht nur der Hand) mit Icon, Abnutzung,
  „verzaubert“ und Preis; Teil wählen → **Konto**, **Bar** (wenn Bargeld erlaubt) oder **Werkstattmarke (n)**. Liegt
  zwischen Anzeige und Klick etwas anderes im Platz, wird nichts abgebucht. Daneben die Aufträge mit Restzeit und
  **Abholen**, sobald etwas fertig ist.
- **Farmwelt-Zeit im Fenster:** Angebot der TwoGG Farmwelt (z. B. +60 Min für 25 WLC, einmal pro Woche, gilt bis
  05:00), heute übrige Zeit, Sperrgrund und Hinweise, **Kaufen**. Angebunden per Reflection an
  `de.twogg.farmwelt.TimeShop.statusJson/buyJson` (Farmwelt mit dieser Schnittstelle nötig); fehlt sie: „Farmwelt nicht
  verfügbar“.
- **Tierheim im Fenster:** Tierart-Kacheln mit Preis → Aussehen (deutsche Namen) → Name im Eingabefeld (höchstens 24
  Zeichen, Hinweis bei unerlaubten Zeichen) → **Konto**/**Bar**. Oben eigene Haustiere x/3 und Wochenstand bzw. nächste
  Adoption. Der Server prüft beim Kauf alles neu (Art, Aussehen, Name, Wochen- und Tierlimit, Abstand, Preis); Spawnen,
  Leine, Axolotl-Eimer, Erstattung bei Fehlschlag und Besitzschutz wie in 0.6.1.s2.
- **Ältere Clients:** Der Server erkennt Clients ab 0.7.0 am neuen Paket `twogg_markt:caps`. Ohne Update bekommen
  Spieler für Werkstatt und Tierheim weiter die Chat-Menüs und für die Zeit das Chat-Angebot der Farmwelt
  (`farmwelt zeitkaufen anbieten <spieler>`) – nichts bricht.
- **Reparatur billiger** (neue Standardwerte in `werkstatt`): Grundgebühr Holz/Stein/Leder/Gold 0,5, Kupfer 0,75,
  Eisen/Kette 1, Diamant 2, Netherit 3, Sonstiges 1 WLC; `wearFactor` 1 (vorher 2), `enchantedPercent` 25 (vorher 50).
  **Flüche zählen nicht** als Verzauberung. Beispiele: Diamantspitzhacke 65 % abgenutzt 3,3 WLC, verzaubert 4,1 WLC;
  völlig abgenutztes, verzaubertes Netherit-Schwert 7,5 WLC (vorher 27). **Bestehende `markt.json` behalten ihre
  Werte** – Umstellung siehe KONFIGURATION.md („Bestehende Datei umstellen“).
- Neu: `server/BrandtService`, `server/Reply`, `compat/FarmweltCompat`, `Views.Brandt` (+ `WerkstattInfo`,
  `RepairLine`, `OrderLine`, `ZeitInfo`, `TierheimInfo`, `ArtLine`, `VarLine`), Paket `Payloads.Caps`; Laden-Aktionen
  `repair`, `pickup`, `zeit_buy`, `pet_buy`. Tests: `WerkstattTest` (neue Preise, Flüche), `WerkstattClientTest` und
  `TierheimClientTest` jetzt mit Fenster-Teil und dem Chat-Ablauf als alter Client.

## 0.6.1+26.1.2.s2 – 30.11.2026 – Brandts Tierheim (nur Server)

Reines Server-Update (Kennung `.s2`): Die Clients behalten 0.6.1, der Kit-Updater bietet kein Client-Update an.

- **Brandts Tierheim:** Spieler adoptieren bei Brandt gegen WLC ein Haustier – **Katze 20, Hund 30, Papagei 20,
  Axolotl 20, Frosch 15, Hase 15 WLC**. **Eine Adoption pro Woche** (Woche ab Montag 05:00 Europe/Berlin, Sommer- und
  Winterzeit beachtet) und **höchstens 3 lebende Haustiere** je Spieler. Brandts Dialog bekommt die Antwort
  „Ein Haustier.“ → `markt tierheim oeffnen {player}`.
- **Ablauf im Chat** (kein Fenster, kein Client-Update): Tier wählen → Aussehen wählen (Katze 11 Fellarten, Hund 9,
  Papagei 5, Axolotl 5, Frosch 3, Hase 6 – alle mit deutschen Namen) → **[Namen eingeben]** füllt
  `/tierheim name <schlüssel> ` in die Chatzeile, der Spieler tippt den Namen (höchstens 24 Zeichen, keine
  Formatcodes, keine Steuerzeichen) → „Brandt: Eine Katze, schwarz, namens „Mieze“ – 20 WLC. [Konto] [bar]
  [Anderer Name] [Abbrechen]“ → Tier erscheint **direkt neben dem Spieler** auf freiem Boden.
- **Tiere:** Katze, Hund, Papagei gezähmt (Besitzer = Spieler, folgen, sitzen auf Befehl); Frosch und Hase benannt und
  **an der Leine des Spielers** (Leine gratis); Axolotl als **benannter Axolotl-Eimer** im gewählten Aussehen (kein
  Inventarplatz → nicht angeboten). Alle dauerhaft (verschwinden nicht), mit Tags `twogg_markt.haustier:<uuid>` und
  `twogg_markt.tier:<id>`; der Axolotl nimmt sie beim Auskippen und Wiedereinfangen mit (Mixin `AxolotlBucketMixin`).
- **Sicher bezahlt:** Erst wird alles vorbereitet (Tier erzeugt, freier Platz gesucht), dann abgebucht; kein Platz
  (eingemauert, im Wasser) → nichts abgebucht, erscheint das Tier trotzdem nicht → sofort zurückgebucht. Jeder Schritt
  hat einen eigenen **Einmal-Schlüssel** (2 Minuten, `tierheim.offerSeconds`, nur 8 Blöcke um Brandt); der Knopf zum
  Bezahlen gilt genau einmal.
- **Schutz:** Fremde Spieler (keine Admins) können Haustiere nicht verletzen (auch nicht mit Pfeilen oder TNT),
  anleinen, reiten, einfangen oder benutzen; der Besitzer schon.
- **Buchführung** in den Weltdaten (`tierheim`): je Spieler die lebenden Haustiere und die Woche der letzten Adoption.
  **Tod streicht** das Tier aus der Liste (Meldung an den Besitzer), das 3er-Limit zählt nur die Liste. Weltdaten und
  Spielerdaten werden nach jeder Adoption sofort geschrieben.
- **Verwaltung:** `/markt tierheim admin liste [name]`, `admin zuruecksetzen <name>` (Wochenlimit), `admin entfernen
  <name> <kennung|tiername>` (aus der Liste streichen). Journal-Quelle `markt:tierheim`.
- Neuer Abschnitt `tierheim` in `config/twogg-markt/markt.json` (fehlt er, wird er beim Start mit den Standardwerten
  ergänzt; alle anderen Einstellungen bleiben).
- Neu: `core/Tierheim`, `server/TierheimService`, Mixin `AxolotlBucketMixin`; Unit-Test `TierheimTest`, Client-Test
  `TierheimClientTest`.

## 0.6.1+26.1.2.s1 – 29.11.2026 – Brandts Werkstatt (nur Server)

Reines Server-Update (Kennung `.s1`): Die Clients behalten 0.6.1, der Kit-Updater bietet kein Client-Update an.

- **Brandts Werkstatt:** Spieler geben Brandt ein beschädigtes Werkzeug, eine Waffe oder ein Rüstungsteil (alles mit
  Haltbarkeit), zahlen eine Gebühr in WLC und holen es nach **einer Stunde echter Zeit** repariert ab – volle
  Haltbarkeit, Verzauberungen und alle anderen Datenkomponenten exakt erhalten, keine höheren Amboss-Kosten.
  Bedienung im **Chat mit klickbaren Texten** (das Laden-Fenster kann keinen eigenen Werkstatt-Reiter darstellen, ohne
  Client-Code zu ändern): Brandt nennt den Preis, **[Abgeben – … zahlen]** / **[bar]** / **[Abbrechen]**, Fertigmeldung
  „Brandt: Deine Spitzhacke ist fertig – hol sie im Materiallager ab. [Abholen]“ (offline: beim nächsten Login).
  Befehle `/werkstatt` (`liste`), `/werkstatt abgeben`, `/werkstatt abgeben konto|bar|marke`, `/werkstatt abholen`.
- **Gebühr** nach Material und Abnutzung: Holz/Stein/Leder/Gold 1, Kupfer 1,5, Eisen/Kette 2, Diamant 4, Netherit 6,
  Sonstiges 2 WLC, plus bis zu 2 × Grundgebühr anteilig nach Abnutzung, verzaubert + 50 %, auf 0,1 gerundet.
  Unbeschädigte Teile lehnt Brandt ab. Höchstens 3 Aufträge je Spieler gleichzeitig. Alles in `werkstatt` in
  `config/twogg-markt/markt.json` (fehlt der Abschnitt, wird er mit den Standardwerten ergänzt).
- **Bei Brandt:** Abgeben und Abholen nur, nachdem der Storyteller-NPC `markt werkstatt oeffnen {player}` ausgeführt hat
  – oder wenn der Spieler Brandts Laden geöffnet hat – und höchstens 8 Blöcke davon (`werkstatt.onlyAtNpc`). Beim
  Öffnen des Ladens erinnert Brandt an fertige Teile.
- **Werkstattmarken:** Guthaben bei Brandt (kein Gegenstand – kann nicht verloren gehen, verdoppelt oder gestohlen
  werden). Eine Marke macht einen Auftrag gratis (Wartezeit bleibt). Brandt fragt „Werkstattmarke einlösen? [Ja]
  [Nein, zahlen]“ (`werkstatt.tokenAuto` = ohne Rückfrage). Vergeben werden sie von **TwoGG Icebreaker ab 1.41.10.s1**
  für jede geleistete Schicht über die neue Schnittstelle `de.twogg.markt.api.MarktWerkstatt.giveToken(UUID, Name,
  Schlüssel[, schon gemeldet])` – derselbe Schlüssel (Schichttag) zählt nur einmal; Marken, die der Aufrufer nicht
  selbst melden konnte (Spieler offline ausgestempelt), meldet Brandt, sobald der Spieler online ist.
- **Sicher gelagert:** Aufträge stehen in den Weltdaten (`werkstatt`, atomar gespeichert). Nach Abgeben und Abholen
  werden Weltdaten **und** Spielerdaten sofort geschrieben – ein Absturz kann ein Teil höchstens verdoppeln, nie
  verlieren. Volles Inventar beim Abholen: der Rest bleibt bei Brandt (nichts fällt auf den Boden). Items, die der
  Server nicht mehr kennt, bleiben gespeichert.
- **Verwaltung:** `/markt werkstatt admin liste` (alle offenen Aufträge mit Knöpfen), `admin fertig <name>`,
  `admin zurueckgeben <name>` (unrepariert zurück, Gebühr und Marken erstattet), `admin marken <name> <anzahl>`.
  Journal-Quelle `markt:werkstatt`.
- Neu: `core/Werkstatt`, `server/WerkstattService`, `api/MarktWerkstatt`, Mixin `PlayerListAccessor`; Unit-Test
  `WerkstattTest`, Client-Test `WerkstattClientTest`.

## 0.6.1+26.1.2 – 28.11.2026 – Verkaufstheke verschwindet nicht mehr, Stand öffnen/schließen

- **Fehler behoben: „Die Verkaufstheke verschwindet aus dem Inventar.“** Nach dem Standkauf lag die Theke richtig im
  Inventar. Wer sie aber dort aufstellen wollte, wo es nicht erlaubt ist (außerhalb des eigenen Stands, im fremden
  Stand), bekam vom Server ein „Nein“ – der Client hatte das Aufstellen aber schon vorweggenommen und die Theke aus der
  Hotbar genommen. Auf dem Server war sie noch da, am Client unsichtbar bis zum Neu-Einloggen. Jetzt schickt der
  Server nach jedem abgelehnten Bauversuch im Markt (Block setzen, Eimer) sofort das Inventar neu; die Theke bleibt
  sichtbar, der Hinweis sagt „… sie bleibt im Inventar“. Betraf alle Blöcke, die man in fremden Ständen
  setzen wollte.
- Bauschutz prüft beim Setzen die echte Zielstelle: Wer auf eine Schneedecke oder Gras klickt, setzt den Block an
  diese Stelle (nicht darüber) – geprüft wird jetzt genau dort.
- **Stand öffnen/schließen:** Besitzer und Helfer schalten ihren Stand per Knopf („Stand schließen“/„Stand öffnen“
  unter „Mein Stand“ und oben an der Theke) oder mit **Schleichen + Rechtsklick (leere Hand) aufs Standschild**.
  Geschlossen kauft niemand („Stand geschlossen – hier kann gerade nichts gekauft werden.“), Besitzer und Helfer
  räumen weiter ein. Hologramm über dem Stand: **GEÖFFNET**/**GESCHLOSSEN**; Standübersicht: „offen“/„zu“ in der Liste
  und GEÖFFNET/GESCHLOSSEN im Detail. Gespeichert im Stand (`shopOpen`, gab es schon als „Theke auf/zu“), bestehende
  Stände bleiben geöffnet. Unabhängig vom Markt-Event.
- Lose, Miete und Standkauf werden sofort gespeichert (vorher spätestens nach 30 Sekunden): Das Geld ist in dem Moment
  schon abgebucht, ein Absturz dazwischen hätte Lose bzw. den Stand gekostet.
- Neuer Client-Test `StandkaufClientTest` (normaler Spieler ohne Adminrechte, Relog per Welt neu öffnen).

## 0.6.0+26.1.2 – 28.11.2026 – Brandts Lager mit Wochenbestand, leeres Auftragsbrett, Adventskalender bearbeiten

- **Brandts Lager ohne unbegrenzten Vorrat.** Der Laden `materiallager` (Storyteller-NPC Brandt) wird jetzt aus der
  Config gepflegt (`lager` in `config/twogg-markt/markt.json`): genau die Verkaufsliste der Serverleitung, 107 Waren
  (Rohstoffe, Nether/End, vier Verzauberungsbücher mit echten Verzauberungen, Schallplatten Pigstep/Tears,
  Rüstungsbesätze Rippe/Schnauze/Turmspitze, Bannervorlage Schnauze, alle 16 Farbstoffe, Samen, Baustoffe, alle Stämme
  und Laubsorten inkl. Tanne und Kork). Jede Ware hat einen **Wochenbestand für 42 Spieler** und einen Preis, der zur
  Arbeit passt (Stundenlohn 1,5 WLC): Bruchstein 0,4 je Stack, Diamant 4, Reparatur 25 WLC. Tabelle in
  KONFIGURATION.md.
- **Nachschub jeden Sonntag 06:00 (Europe/Berlin)**, auch über Sommer-/Winterzeit: Jede Ware wird bis zum
  Wochenbestand **aufgefüllt, nicht obendrauf gelegt**. War der Server aus, kommt er einmal beim nächsten Start.
- **Verkaufen an Brandt:** Alles von der Liste, zu etwa 60 % des Verkaufspreises beim gleichen Bestand; das hebt den
  Bestand bis zum Lagerplatz (doppelter Wochenbestand), danach „Lager voll“. Überschuss bleibt beim Nachschub liegen
  (`lager.trimSurplus`). Der Schutz gegen die Geldpumpe aus 0.5.2 gilt unverändert; neu prüft der Server, dass die
  Ankaufstelle je Stück nie mehr zahlt, als Brandt mindestens verlangt (auch Roherz → Barren), und warnt sonst.
- Im Fenster steht beim Wochenbestand genau der Preis aus der Config (Grundpreis wird passend umgerechnet), dahinter
  „Nachschub jeden Sonntag 06:00“. Neu: `/markt lager` (Stand, nächster Nachschub, unbekannte Items),
  `/markt lager abgleich`, `/markt lager nachschub`. Feste Verkaufs-/Ankaufszeilen sind in Brandts Lager gesperrt.
- **Auftragsbrett startet leer:** keine Beispielaufträge mehr (`jobs.pool` ist in der Vorlage leer). Marktaufträge gibt
  es nur noch, wenn Admins Vorlagen eintragen; Spieleraufträge wie bisher.
- **Adventskalender bearbeiten:** Marktverwaltung, neue Seite **Advent** (Coins, Text, Item aus der Hand mit allen
  Daten, Item entfernen, Vorlage, alle neu öffnen) und `/markt advent [liste]`, `item <tag>`, `muenzen <tag> <coins>`,
  `text <tag> <text>`, `leeren <tag>`, `standard <tag>|alle`, `zuruecksetzen <spieler>|alle` (OP 2). Gespeichert in
  `event.adventDays`, neues Feld `stack` (kompletter Stapel).
- **Was beim ersten Start mit 0.6.0 passiert** (einmal, mit Kopie `markt.json.vor-0.6.0` von Einstellungen und
  Weltdaten):
  - Einstellungen bekommen `configVersion: 2` und den Abschnitt `lager` mit der Vorlage; die 16 Beispielvorlagen werden
    aus `jobs.pool` genommen (eigene Vorlagen bleiben). Ankauf, Adventskalender und Regeln bleiben, wie sie sind.
  - Weltdaten: Die Beispiel-Marktaufträge (auf dem Server die vier „m41–m44“) verschwinden vom Brett,
    Spieleraufträge bleiben. In Brandts Lager werden feste Verkaufszeilen (unbegrenzter Vorrat) und feste
    Ankaufszeilen entfernt.
  - Brandts Lager wird angelegt bzw. abgeglichen: alle Waren mit vollem Wochenbestand, nächster Nachschub am
    kommenden Sonntag 06:00. Fehlt eine Mod (Autumnal & Winterly, Arts & Crafts), werden deren Waren übersprungen und
    im Log genannt.
- Technisch: `core/Restock` (Termine, Auffüllen), `core/LagerCheck`, `server/LagerService`, `MarktConfig.migrate`,
  `MarktData.migrate`, `Laden.trimSurplus`, `Laden.Ware.managed`. `beispiele/materiallager.json` mit echten Mod-IDs
  (bleibt Beispiel für eigene Läden). Tests: `RestockTest` (Sonntag, Sommer-/Winterzeit, Lücke und doppelte Stunde,
  Nachholen nach Ausfall), `LagerTest` (Liste, Preise nach Seltenheit, 42 Spieler, Lagerplatz, keine Geldpumpe,
  Ankaufstelle), `MigrationTest` (Server-Stand 0.5.2), `AdventAdminTest`; Spieltest: leeres Brett, Brandts Lager
  (Kauf, Verkauf bis Lagerplatz, Nachschub), Adventskalender aus der Hand und per Befehl.

## 0.5.2+26.1.2 – 27.11.2026 – Geldpumpe im Lager-Laden geschlossen

- **Fix: Geldpumpe bei „Waren mit Lager“.** Kauf wurde zum Bestand vor der Entnahme, Ankauf zum Bestand vor dem
  Einlagern gerechnet – bei kleinen Lagern (z. B. Schallplatten: Lager 2, Soll 1) brachte Kaufen und sofort
  Zurückverkaufen +1,2 WLC je Runde. Jetzt gilt je Einheit der Preis beim Bestand nach dem Handel (Kauf nach der
  Entnahme, Ankauf nach dem Einlagern), auch Stück für Stück in Stapelkäufen. `spread` ist auf höchstens 0,95 begrenzt
  (beim Import, beim Laden der Weltdaten und in der Rechnung). Rundung auf 0,1 immer zugunsten des Ladens: Verkauf
  aufgerundet (bisher kaufmännisch), Ankauf abgerundet. Folge: günstige Waren kosten oft 0,1 mehr als bisher, kleine
  Lager beim Soll spürbar mehr. Fenster und `/markt laden info` zeigen den Preis der nächsten Einheit.
- **Fix: NaN/unendlich beim Import** (`spread`, `preis`) wird abgelehnt statt übernommen; fehlerhafte Einträge werden
  übersprungen und gemeldet. NaN im `spread` der Weltdaten wird beim Laden ersetzt; ein Fehler beim Schreiben von
  `markt.json` bricht den Server-Tick nicht mehr ab (wird geloggt).
- **Fix: Lockvogel an der Theke.** Der Kauf schickt den angezeigten Preis und die Stückzahl mit; ist das Angebot
  inzwischen teurer oder kleiner, bricht der Server ab und zeigt das neue Angebot. Ältere Clients schicken nichts mit
  und sind weiter ungeschützt (kein Protokollwechsel, sie funktionieren weiter).
- **Ankauf-Vorlage:** Fichtenholz 8 für 0,1 (bisher 0,2), Kohle 8 für 0,1 (bisher 4 für 0,2), Wolle 16 für 0,3
  (bisher 4 für 0,3) – nicht mehr als das Materiallager mindestens verlangt. Gilt nur für neu angelegte
  `config/twogg-markt/markt.json`.
- Tests: kein Gewinn aus Kauf/Rückverkauf und Verkauf/Rückkauf für jeden Bestand 0 … Lager und 1 … 64 Einheiten aller
  Waren aus `beispiele/`, Zufallsfolgen, Rundung, `spread`-Grenze, Ankauf-Vorlage gegen Materiallager, NaN beim Laden
  und Speichern, Theken-Prüfung.

## 0.5.1+26.1.2 – 24.11.2026 – Auftragsbrett oben klickbar

- **Fix: Auftragsbrett nur unten klickbar.** Das Modell ist zwei Blöcke hoch, Minecraft prüft Klicks aber nur im
  eigenen Blockfeld. Über dem Brett steht jetzt ein unsichtbarer Aufsatz (`twogg_markt:job_board_top`, ohne Item und
  Drop) mit Umriss für Pfosten, Brett, Hakenleiste und Dach; Rechtsklick dort öffnet das Brett darunter. Wird das Brett
  entfernt, verschwindet der Aufsatz; Abbauen des Aufsatzes (Kreativ) baut das Brett mit ab.
- Neu gesetzte Bretter bekommen den Aufsatz sofort (Platz darüber nötig). **Bereits stehende Bretter** werden beim
  ersten Rechtsklick (unten) nachgerüstet, wenn darüber Luft ist.
- Spieltest: Aufsatz vorhanden, mit Umriss, und ein Klick auf die obere Hälfte öffnet das Auftragsbrett.

## 0.5.0+26.1.2 – 23.11.2026 – Waren mit Lager und Preis nach Bestand

- **Waren mit Lager** im Laden: Grundpreis je Einheit, Lagerplatz, Sollbestand. Preis = Grundpreis × 2^((Soll − Bestand)
  / Lager · 2) – leer doppelt, voll halb; jede Einheit einzeln gerechnet. Ankauf = Preis × `spread` (0,6).
- **Lager voll = kein Ankauf** mehr; Geld des Händlers unbegrenzt. **Wöchentliche Lieferung** (Standard Montag 06:00,
  unsichtbar) setzt alle Waren auf Soll – auffüllen und Überschuss weg.
- `/markt laden ware|import|bestand|lieferung|lieferzeit`; Import aus JSON mit Item-ID oder vollem Stapel (Daten wie
  Verzauberungen), unbekannte Items werden gemeldet. Beispiel `beispiele/materiallager.json` (109 Waren).
- `StockMath` mit Tests; Spieltest: Import inkl. Verzauberungsbuch, Ankauf bis Lager voll, Preis fällt, Lieferung.
## 0.4.0+26.1.2 – 23.11.2026 – Server-Laden für NPCs

- **Laden**: feste Preise, unbegrenzter Vorrat, Verkauf und Ankauf (mit Tagesgrenze je Spieler), Fenster mit den Seiten
  Kaufen/Verkaufen (`LadenScreen`). Kein Block: `/markt laden oeffnen <id> <spieler>` – z. B. aus einer Storyteller-Seite
  („NPC angesprochen“ → Befehl als Konsole), so wird jeder Storyteller-NPC mit eigenem Skin zum Händler.
- Verwaltung per `/markt laden neu|verkauf|ankauf|info|liste|entfernen|untertitel|auf|zu|loeschen`; Ware aus der Hand
  oder per Item-ID. Daten in `markt.json` → `laeden`.
- Spieltest: Laden anlegen, per Konsole öffnen, 4 Fackeln kaufen, Kohle bis zur Tagesgrenze verkaufen.
## 0.3.0+26.1.2 (22.11.2026)

- **Markt-Handbuch:** eigenes Buch (Item `twogg_markt:handbuch`) mit Doppelseiten, Ledereinband und Pergament:
  Titelseite, anklickbares Inhaltsverzeichnis, farbige Lesezeichen je Kapitel, acht Kapitel (Willkommen, Stand, Theke,
  Geld ohne Stand, Bezahlen, Weihnachtsmarkt, Befehle, Tipps) mit 14 Bildern aus dem Spiel (Klick vergrößert).
  Blättern mit Pfeilen, Tasten oder Mausrad, Seitenumblättern-Klang. Zahlen kommen live aus der Server-Config. Beim
  ersten Betreten einmal ins Inventar (`guide.giveOnJoin`), sonst `/markt handbuch` oder Kreativ-Tab.
- **Neue Modelle** für alle Markt-Blöcke, detailliert im Blockbench-Stil mit eigenen Texturen (32 Texel je Block):
  Verkaufstheke mit Auslage (Apfelkiste, Lebkuchen, Preisschild), Tannengirlande und kleiner rot-weißer Markise mit
  Lichterkette; Standschild mit Goldrahmen, Schneedach, Tannenzweig und Laterne; Ankaufstelle mit Messingwaage,
  Holzkiste, Getreidesack und Preistafel unter einem Schneedach; Auftragsbrett als Pinnwand mit Zetteln, Nadeln,
  Kopfschild „AUFTRÄGE“, Girlande und Satteldach; Losbude als kleine Bude mit Losrad, Losglas und gestreiftem Dach;
  Adventskalender als Holzhäuschen für die Wand mit 24 nummerierten Türchen, Schneedach, Eiszapfen und Kamin;
  verstecktes Geschenk mit Schleife, Anhänger und kleinem Zweitgeschenk. Leuchtende Lichter/Laternen auch nachts,
  passende Item-Ansichten (GUI, Hand, Rahmen) und Partikel. Kollision und Umriss folgen den Modellen.
- Erzeugt von `tools/modelle.py` (deterministisch; prüft auf Z-Fighting, ganze Texel, doppelte Elemente,
  22,5°-Rotationen, Grenzen −16…32), Vorschau ohne Spiel mit `tools/modell_vorschau.py`. Ersetzt `tools/textures.py`.
- Spieltest-Bilder sind jetzt sauber (keine Meldungen/Chat, Weltbilder ohne HUD) – daraus macht
  `tools/handbuch_bilder.py` die Bilder des Handbuchs. Kulisse ist eine verschneite Weihnachtsmarkt-Gasse
  (`MarktKulisse`), am Ende eine Abnahme aller Modelle in verschiedenen Ausrichtungen bei Tag und Nacht.
- Technisch: `content/guide/` (`HandbookLayout` setzt Text und Bilder mit der echten Schrift auf die Seiten,
  `GuideBook`, `GuideService`), `client/HandbookScreen`, Ansicht `handbuch` mit den Werten, Weltdaten `guideGiven`,
  Unit-Test `HandbookLayoutTest`, Spieltest `HandbuchClientTest`.

## 0.2.2+26.1.2 (18.11.2026)

- Behoben: Nach einer Auszahlung (Standkasse, Ankauf, Aufträge, Geschenke, Gutschriften beim Login) wird der Markt
  sofort gespeichert. Vorher lag das Geld schon bei der Bank, der Markt merkte sich die geleerte Kasse aber erst beim
  nächsten Speichern (alle 30 s) – nach einem Absturz dazwischen wurde dieselbe Kasse ein zweites Mal ausgezahlt.
- Behoben: Ist `config/twogg-markt/markt.json` fehlerhaft, liegt jetzt eine Kopie `markt.json.broken-<Zeit>` daneben.
  Speichern im Admin-Fenster hätte die Handarbeit sonst mit den Standardwerten überschrieben.
- Behoben: „Kasse leeren“ an der Theke meldete „bar ausgezahlt“, obwohl Bargeld für Stände abgeschaltet war oder der
  Betrag nur vorgemerkt wurde; ist Bargeld aus, geht der Betrag jetzt aufs Konto.
- Spieltest startet ein Kit-Event (seit Economy 0.3 bucht die Bank nur in einem laufenden Event).
- Gebaut gegen TwoGG Kit 1.4.2.

## 0.2.1+26.1.2 (15.11.2026)

- Behoben: Hitboxen von Standschild, Auftragsbrett und Adventskalender drehen jetzt mit der Blickrichtung (vorher
  immer Nord-Ausrichtung, quer zum Modell).
- Entfernt: Wichtelbaum und Lichterkette. Wichteln läuft jetzt an der **Losbude** (zweite Seite „Wichteln“).
  Bereits gesetzte Blöcke verschwinden beim Laden der Welt.
- Behoben: Ein verspätetes „Fenster zu“ konnte die Sitzung eines gerade neu geöffneten Fensters desselben Typs
  beenden (Aktionen wurden dann still abgewiesen). Fenster haben jetzt eine Sitzungsnummer.

## 0.2.0+26.1.2 (15.11.2026)

**Hologramme und Weihnachtsmarkt-Event**

- Hologramme über jedem Stand (Vanilla-TextDisplay, für alle sichtbar): Name, Status, Preis bzw. Besitzer und
  Angebote, im Event die Stimmen.
- Event mit Öffnungszeiten oder Start per Befehl/Verwaltung: Eröffnung mit Titel und Glocken, Bossbar, Ankündigungen,
  Siegerehrung, Abbruch mit Rückgabe.
- Mitmachen: Losbude, Wichtelbaum, Geschenkesuche, Adventskalender (neue Blöcke).
- Wettbewerb: Abstimmung schönster Stand, Bestenlisten (Umsatz, Aufträge, Räumdienst, Geschenke), Preise für Platz 1–3,
  Feuerwerk, Bestenliste-Tafel als Hologramm.
- Atmosphäre: Weihnachtslieder als Glockenspiel, TwoGG-Atmos-Preset im Marktgelände, Schneefall, Lichterkette.
- Neue Seiten „Event“ in Standübersicht und Marktverwaltung, Regel „Hologramme“.
- 22 JUnit-Tests, Client-Test mit 32 Screenshots.

## 0.1.0+26.1.2 (15.11.2026)

Erste Fassung für den Weihnachtsmarkt auf Winterland.

- Stände mit dem Marktplaner einzeichnen, Umrisse nach Status, Leerzustand sichern und zurücksetzen.
- Mieten pro Zeitraum (Standard 1 Tag), verlängern, kündigen mit Teil-Erstattung, kaufen und zurückgeben; Preise in €
  zum Wertkurs der Economy; Warnungen vor Ablauf, Freigabe mit Auszahlung der Kasse.
- Bauschutz in Ständen, Helfer pro Stand.
- Verkaufstheke: Angebote aus der Hand, Verkauf aus Lagerkisten im Stand, Konto oder bar, Marktgebühr, Standkasse.
- Nebenverdienste: Ankauf mit fallendem Tagespreis, Auftragsbrett mit Markt- und Spieleraufträgen (Treuhand,
  Abholfach), Räumdienst in Räumzonen.
- Vorgemerkte Auszahlungen für Spieler, die offline sind oder keinen aktiven Charakter haben.
- Marktverwaltung im TwoGG Kit (Toolbox-Kachel „Markt“) und `/markt`-Befehle.
- 13 JUnit-Tests, Client-Test im echten Spiel mit 23 Screenshots.
