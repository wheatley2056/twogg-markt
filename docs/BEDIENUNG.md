# Bedienung: TwoGG Markt

## Grundbegriffe

| Begriff | Bedeutung |
|---|---|
| **Stand** | Ein vom Admin eingezeichneter Quader (Boden bis Dach). Kann frei, vermietet, verkauft oder gesperrt sein. |
| **Zeitraum** | Mieteinheit, Standard ein Tag Echtzeit (`stalls.periodMinutes = 1440`). |
| **Standkasse** | Einnahmen der Verkaufstheke. Der Markt hält sie, bis der Besitzer sie leert. |
| **Helfer** | Spieler, die der Besitzer einträgt. Sie bauen mit, öffnen Kisten und verwalten die Theke, leeren aber nicht die Kasse. |
| **Konto / Bar** | Bezahlt wird über TwoGG Economy: vom Konto (Standard) oder mit Bargeld aus dem Inventar. Umschalten mit dem Knopf „Konto“/„Bar“. Bargeld lässt sich in den Regeln abschalten. |

Preise für Stände und die Theke stehen in **€** und werden zum aktuellen Wertkurs der Bank in Coins umgerechnet
(aufgerundet auf 0,1). Fällt der Kurs, wird die Miete in Coins teurer. Preise an Theken setzen die Spieler direkt in Coins.

## Für Spieler

### Markt-Handbuch (seit 0.3.0)

Ein eigenes Buch (Item `twogg_markt:handbuch`): Rechtsklick öffnet eine **Doppelseite** mit Ledereinband und Pergament.
Links die Titelseite, rechts das **Inhaltsverzeichnis zum Anklicken**; danach Kapitel zu Stand, Theke, Geld ohne Stand,
Bezahlen, Weihnachtsmarkt, Befehlen und Tipps – mit **Bildern aus dem Spiel** (Klick vergrößert ein Bild). Am rechten
Rand stecken farbige **Lesezeichen** je Kapitel. Blättern: „◀ zurück“ / „weiter ▶“, Pfeiltasten, A/D, Bild ↑/↓ oder
Mausrad; Pos1 springt zum Anfang. Die Zahlen im Text (Gebühr, Preise, Grenzen) schickt der Server aus der aktuellen
Config mit. Jeder bekommt es beim ersten Betreten einmal (`guide.giveOnJoin`), `/markt handbuch` gibt jederzeit ein
neues; auch im Kreativ-Tab.

Text: `src/main/resources/assets/twogg_markt/handbuch/de_de.txt` (Auszeichnung `# Kapitel`, `## Abschnitt`, `- Punkt`,
`![bild] Unterschrift`, Platzhalter wie `{fee}`). Bilder: `textures/gui/handbuch/<bild>.png` (16:9, 384 × 216), erzeugt von
`tools/handbuch_bilder.py` aus den Screenshots des Spieltests (`./gradlew runClientGameTest`, dann das Skript).

### Markt öffnen

| Weg | Was passiert |
|---|---|
| `/markt` | Standübersicht, für alle Spieler |
| Rechtsklick aufs **Standschild** | dieselbe Übersicht, der Stand vor dem Schild ist vorausgewählt |
| `/markt zeigen` | Stände in 48 Blöcken Umkreis 30 Sekunden lang als Partikel-Umriss |
| Stand betreten | Hinweis über der Hotbar („Stand „…“ – frei · Miete 1,5 WLC/Tag · /markt“); freie Stände blinken kurz als Umriss |

### Seiten der Standübersicht

| Seite | Inhalt |
|---|---|
| **Stände** | Liste aller Stände (Punkt = Status; vergebene Stände mit „offen“ bzw. „zu“), rechts der gewählte (vergeben: GEÖFFNET/GESCHLOSSEN): Beschreibung, Größe, Lage, Miete pro Zeitraum, Kaufpreis. Unten Zeiträume wählen (−/+), Konto/Bar, „Mieten …“ bzw. „Verlängern …“ und „Kaufen …“ (zweiter Klick bestätigt). |
| **Mein Stand** | Status und Restzeit, Kasse, Umsatz, Angebote. Knöpfe: Kasse leeren, Stand schließen/öffnen, Theke kaufen (weitere Theke), +1 Zeitraum, Kündigen bzw. Zurückgeben (zweiter Klick bestätigt). Rechts die Helfer: anklicken entfernt, Namen tippen + „+“ fügt hinzu (nur Spieler, die online sind). |
| **Verdienen** | Kurzübersicht über alle Verdienstmöglichkeiten auf dem Markt |

Regeln beim Mieten und Kaufen:

- Pro Spieler höchstens `stalls.maxPerPlayer` Stände gleichzeitig (Standard 1).
- Mieten: höchstens `maxPeriods` Zeiträume im Voraus (pro Stand, Standard 7). Verlängern hängt hinten an.
- Ein gemieteter Stand kann gekauft werden; die restliche Miete verfällt.
- Beim ersten Anmieten oder Kaufen gibt es eine **Verkaufstheke** ins Inventar.
- **Kündigen** (Miete): Erstattung `rentRefundPercent` (50 %) der ganzen, noch nicht angefangenen Zeiträume. Seit
  0.7.1.s1 gerechnet mit dem tatsächlich gezahlten Betrag und der beim Buchen gültigen Zeitraumlänge (anteilig nach
  Restzeit, höchstens das Gezahlte). Ändert ein Admin später Preis oder Zeitraum, ändert das die Erstattung laufender
  Mieten nicht mehr.
- **Zurückgeben** (Kauf): Der Markt zahlt `buybackPercent` (50 %) des Kaufpreises zurück.
- Kurz vor Ablauf kommt eine Nachricht (1 Stunde und 10 Minuten vorher). Seit 0.7.1.s1 bekommen auch Mieter, die
  gerade offline sind, sie beim nächsten Login (solange die Miete noch läuft). Danach ist der Stand frei, die Kasse wird
  ausgezahlt (offline: beim nächsten Login), Angebote und Helfer werden gelöscht.
- Seit 0.7.1.s1: Wird ein Stand frei (Ablauf, Kündigung, Zurückgeben, Räumung oder Löschen durch die Marktleitung),
  kommt die **Ware aus allen Kisten des Stands** (Truhen, Fässer, Shulkerkisten, Öfen, Trichter …) ins **Abholfach** des
  bisherigen Besitzers – abholen am Auftragsbrett oder an der Losbude. Vorher blieb sie in den Kisten und gehörte dem
  Nachmieter. Ebenso beim Zurücksetzen eines vergebenen Stands durch die Marktleitung; Zurücksetzen leert jetzt immer
  alle Kisten, auch wenn sie schon im Leerzustand stehen.
- Seit 0.7.0.s1: Mietet oder kauft jemand einen Stand, dessen Miete gerade erst abgelaufen ist (bevor der Server ihn
  freigegeben hat), geht die alte Kasse zuerst an den Vormieter (offline: beim nächsten Login). Der neue Besitzer
  übernimmt nie eine fremde Kasse.

### Bauen im Stand

Besitzer und Helfer bauen und bauen ab wie überall. Für alle anderen sind Blöcke, Kisten, Türen, Rahmen und
Rüstungsständer im Stand gesperrt („Das ist der Stand von …“). Tiere und Monster lassen sich weiter angreifen.
Die Markt-Blöcke (Theke, Standschild, Ankauf, Auftragsbrett) kann jeder benutzen. Die Verkaufstheke lässt sich nur im
eigenen Stand aufstellen; daneben gibt es den Hinweis „… sie bleibt im Inventar“. Seit 0.6.1 bekommt der Client
nach jedem abgelehnten Bauversuch das Inventar neu, vorher war das Item bis zum Neu-Einloggen unsichtbar.

An der Standgrenze (seit 0.7.1.s1):

- Eine Truhe direkt neben einer Truhe eines fremden Stands lässt sich nicht aufstellen – sie würde sich mit ihr zur
  Doppeltruhe verbinden und deren Inhalt von außen zugänglich machen. Eine schon vorhandene Doppeltruhe über die Grenze
  öffnet von außen nur, wer im Stand bauen darf.
- Trichter und Trichterloren außerhalb eines Stands saugen nichts aus dessen Kisten (auch nicht über die äußere Hälfte
  einer Doppeltruhe). Trichter im eigenen Stand funktionieren wie gewohnt; Trichterloren saugen nie aus Ständen.

### Verkaufstheke

1. Theke in den eigenen Stand stellen. Ware in **Truhen, Fässer oder Shulkerkisten innerhalb des Stands** legen.
2. Rechtsklick auf die Theke → Seite **Verwalten**: die Ware in die Hand nehmen, **Preis** (Coins pro Kauf) und
   **Stück** (pro Kauf) eintragen, **Anbieten**. Bis zu 12 Angebote (`shop.maxOffers`).
3. Ein Angebot anklicken füllt die Felder; **Ändern** übernimmt Preis und Stück, **Entfernen** löscht es.
4. Kopfzeile: **Stand schließen/Stand öffnen**, **Kasse leeren** (nur der Besitzer; mit „Bar“ als Bargeld).

### Stand öffnen und schließen (seit 0.6.1)

Besitzer und Helfer schalten ihren Stand auf **geöffnet** oder **geschlossen**:

- Knopf **Stand schließen/Stand öffnen** unter „Mein Stand“ (`/markt`) oder oben an der Theke,
- oder **Schleichen + Rechtsklick mit leerer Hand aufs Standschild** (ohne Schleichen öffnet das Schild wie bisher die
  Standübersicht; Fremde bekommen auch mit Schleichen nur die Übersicht).

Geschlossen kann an keiner Theke des Stands gekauft werden („Stand geschlossen – hier kann gerade nichts gekauft
werden.“). Besitzer und Helfer räumen weiter ein, legen Angebote an und leeren die Kasse. Das Hologramm über dem Stand
zeigt **GEÖFFNET** (grün) bzw. **GESCHLOSSEN** (rot), die Standübersicht „offen“/„zu“ in der Liste. Der Zustand steht in
den Weltdaten (`shopOpen` am Stand) und übersteht Neustarts; bestehende und neu vergebene Stände sind geöffnet. Das
gilt unabhängig vom Markt-Event (Öffnungszeiten, Losbude, Siegerehrung); mit `event.onlyDuringEvent: true` verkaufen
Theken zusätzlich nur während des Events.

Angebote vergleichen Item **und alle Daten** (Name, Verzauberung …): Verkauft wird nur Ware, die genau der Vorlage
entspricht. Die Spalte „Vorrat“ zeigt, wie viele Käufe die Kisten noch hergeben.

**Käufer** sehen alle Angebote mit Vorrat, wählen eins, stellen die Menge (−/+) und Konto/Bar ein und drücken
„Kaufen · Betrag“. Die Ware kommt ins Inventar (was nicht passt, fällt vor die Füße). Vom Betrag geht die Marktgebühr
(`shop.feePercent`, 5 %, mindestens 0,1) ab; sie wird vernichtet. Der Rest landet in der Standkasse, der Besitzer
bekommt eine Nachricht über der Hotbar. Am eigenen Stand kann man nicht kaufen.

### Ankauf

Rechtsklick auf die **Ankaufstelle**. Jede Zeile: Item, „n Stück → Preis“, wie viele Bündel man dabeihat und wie
viele man heute noch verkaufen darf. **1×** verkauft ein Bündel, **Alle** so viele wie möglich. Bezahlt wird aufs
Konto (oder bar, `buyer.payCash`).

- Der Preis fällt mit jedem verkauften Bündel (alle Spieler zusammen) linear bis auf `minFactor` (30 %) beim
  Tagesbedarf und erholt sich in `recoverMinutes` (24 Stunden) wieder. Grün = voller Preis, gelb = unter der Hälfte.
- Gezählt werden nur unbeschädigte Stapel aus dem Hauptinventar; Namen und Daten sind egal.
- Fällt ein Preis auf 0, kauft der Markt das Item an diesem Tag nicht mehr.

### Laden (seit 0.4.0)

Ein **Server-Laden** gehört keinem Spieler und braucht keinen Stand: feste Preise ohne Bestand oder Waren mit Lager
(siehe unten; Brandts Lager hat seit 0.6.0 nur Waren mit Lager). Er hat zwei
Seiten: **Kaufen** (Ware wählen, Menge −/+, Konto/Bar, „Kaufen · Betrag“) und **Verkaufen** (was der Laden ankauft,
„1×“ oder „Alle“, bis zur Tagesgrenze). Geöffnet wird er nicht über einen Block, sondern **per Befehl** – gedacht für
NPCs: Im Storyteller eine Seite mit Auslöser „NPC angesprochen“ und der Aktion „Befehl“ (als Konsole)
`markt laden oeffnen <id> {player}`. Das Fenster bleibt gültig, solange man höchstens 8 Blöcke von der Stelle entfernt
ist, an der es aufging. Keine Marktgebühr; Ankauf zahlt wie die Ankaufstelle (`buyer.payCash`).

#### Waren mit Lager (seit 0.5.0)

Statt fester Preise kann ein Laden **Waren mit Lagerbestand** führen. Jede Ware hat einen Grundpreis je Einheit
(z. B. 64 Bruchstein), einen **Lagerplatz** (Obergrenze) und einen **Sollbestand**.

- **Preis nach Bestand:** Beim Sollbestand gilt der Grundpreis. Je leerer das Lager, desto teurer (leer = doppelt), je
  voller, desto billiger (voll = halb). Jede Einheit wird einzeln gerechnet – wer viel auf einmal kauft oder verkauft,
  merkt, wie der Preis mitwandert. Seit 0.5.2 gilt je Einheit der Preis beim Bestand **nach** dem Handel: Kauf zum
  Bestand nach der Entnahme, Ankauf zum Bestand nach dem Einlagern. Das Fenster zeigt immer den Preis der nächsten
  Einheit. Gerundet wird auf 0,1 zugunsten des Händlers (Verkauf auf, Ankauf ab).
- **Ankauf** zum Preis × `spread` (Standard 0,6, höchstens 0,95 – größere Werte werden begrenzt): Kaufen und
  zurückverkaufen (oder umgekehrt) lohnt nie, auch nicht in beliebigen Folgen.
- Kleine Lager (z. B. Lager 2, Soll 1) haben eine steile Kurve: Die einzige Einheit beim Soll kostet dann schon den
  Preis des leeren Lagers (doppelt). Für Einzelstücke lieber Lager ≥ 4 wählen.
- **Lagerplatz begrenzt:** Ist das Lager voll, nimmt der Händler nichts mehr an („Lager voll“). 100 Stacks Bruchstein
  bringen also nicht 100-mal Geld – nur so viel, wie ins Lager passt, und das immer billiger. Das Geld des Händlers ist
  unbegrenzt.
- **Lieferung (unsichtbar):** Einmal pro Woche (Standard Montag 06:00, Brandts Lager Sonntag 06:00) füllt das
  Versorgungsschiff jede Ware bis zum Sollbestand auf – nicht obendrauf. Überschuss nimmt es bei selbst angelegten
  Läden mit (wie bisher); in Brandts Lager bleibt er liegen (`lager.trimSurplus`). War der Server zum Termin aus, kommt
  die Lieferung einmal beim nächsten Start.
- Im Fenster steht je Ware „Lager knapp/normal/gut gefüllt/voll“, beim Ankauf „noch Platz für n“.
- **Kein Platz im Inventar (seit 0.7.0.s1):** Gekauft wird nur, was ins Inventar passt (freie Plätze und angefangene
  Stapel derselben Ware). Passt nichts: „Nicht genug Platz im Inventar.“ und es wird nichts abgebucht; passt nur ein
  Teil, wird nur dieser Teil gekauft und bezahlt („Mehr passt nicht ins Inventar.“). Nichts fällt mehr bezahlt vor die
  Füße. Das gilt auch an den Verkaufstheken der Stände.
- **Nicht so schnell (seit 0.7.0.s1):** Zwischen zwei Käufen, Verkäufen, Lieferungen, Aushängen, Kasse leeren,
  Loskäufen oder Reparaturaufträgen bei Brandt liegen je Spieler mindestens 120 ms. Ein zu schneller Klick wird verworfen, über der Hotbar steht kurz „Nicht so
  schnell – einen Moment.“

#### Brandts Lager (seit 0.6.0)

Der Händler **Brandt** im Materiallager (Storyteller-NPC, Befehl `markt laden oeffnen materiallager {player}`) verkauft
die Verkaufsliste der Serverleitung: Rohstoffe, Nether- und End-Sachen, Verzauberungsbücher (Reparatur, Haltbarkeit III,
Effizienz IV, Huschen III), Schallplatten, Rüstungsbesätze, alle 16 Farbstoffe, Samen, Baustoffe, alle Stämme und
Laubsorten (auch Tanne und Kork). **Kein unbegrenzter Vorrat:** Jede Ware hat einen Wochenbestand (für 42 Spieler
bemessen), der **jeden Sonntag um 06:00 (Europe/Berlin)** wieder aufgefüllt wird. Ist etwas ausverkauft, heißt es
„nächste Lieferung abwarten“.

- **Preis:** Im Fenster steht beim vollen Wochenbestand der Preis aus der Liste. Je weniger noch da ist, desto teurer
  (leer etwa doppelt), je voller durch Verkäufe der Spieler, desto billiger.
- **Verkaufen an Brandt:** Was auf der Liste steht, nimmt er zurück, zum Verkaufspreis beim gleichen Bestand ×
  `lager.spread` (auf dem Server 0,4), und das hebt seinen Bestand – seit 0.7.0.s1 aber nur, bis wieder der
  **Wochenbestand** da ist (`lager.buybackToTarget`). Brandt kauft also nur zurück, was Spieler vorher bei ihm gekauft
  haben; danach „Lager voll – nimmt nichts mehr an“, und die Zeile „noch Platz für n“ zeigt, wie viel bis zum
  Wochenbestand fehlt. (Bis 0.7.0 ging es bis zum Lagerplatz, dem doppelten Wochenbestand.)
- **Nur Verkauf (seit 0.7.0.s1):** Waren mit eigenem `spread` 0 kauft Brandt nicht an – sie stehen nur unter „Kaufen“,
  nicht unter „Verkaufen“. Das gilt für die **Verzauberungsbücher** (Dorfbewohner der Farmwelt liefern sie fast
  umsonst).
- **Kein Gewinn aus Hin und Her:** Kaufen und sofort zurückverkaufen (oder umgekehrt) bringt nie Geld (wie seit 0.5.2).
  Die Ankaufstelle zahlt je Stück nie mehr, als Brandt mindestens verlangt (auch Roherz → Barren).
- Seltenes ist knapp und teuer: Reparatur 25 WLC (4 pro Woche), Huschen III 20 WLC, Schallplatten etwa 12–15 WLC,
  Rüstungsbesätze etwa 10–15 WLC (je 2 pro Woche). Massenware wie Bruchstein kostet 0,4 WLC je Stack. Die ganze
  Liste mit Preisen steht in KONFIGURATION.md.

Die Liste, Preise und Bestände stehen in `config/twogg-markt/markt.json` unter `lager` (siehe KONFIGURATION). Nach
Änderungen `/markt reload` – Bestände bleiben, neue Waren starten beim Wochenbestand. `/markt lager` zeigt den Stand
(Waren, nächster Nachschub, Items, die der Server nicht kennt). Feste Verkäufe (`/markt laden verkauf`) und fester
Ankauf (`/markt laden ankauf`) sind in Brandts Lager gesperrt.

#### Brandts Fenster: Werkstatt, Farmwelt-Zeit, Tierheim (seit 0.7.0)

Brandts Laden hat fünf Reiter: **Kaufen | Verkaufen | Werkstatt | Farmwelt-Zeit | Tierheim** (nur bei Brandt, nicht in
anderen Läden). Brandts Dialog öffnet das Fenster gleich auf dem passenden Reiter:

| Antwort im Dialog | Befehl (Storyteller, als Konsole) | Reiter |
|---|---|---|
| „Material“ | `markt laden oeffnen materiallager {player}` | Kaufen |
| „Reparatur“ | `markt werkstatt oeffnen {player}` | Werkstatt |
| „Mehr Zeit draußen“ | `markt zeit oeffnen {player}` | Farmwelt-Zeit |
| „Ein Haustier“ | `markt tierheim oeffnen {player}` | Tierheim |

Das Fenster gilt, solange man höchstens 8 Blöcke von der Stelle entfernt bleibt, an der es aufging („bei Brandt“). Im
Chat erscheinen nur noch kurze Meldungen: erledigte Käufe und Aufträge, „Deine Spitzhacke ist fertig“, „Dein Haustier …
ist gestorben“.

**Ältere Clients:** Wer das Markt-Update 0.7.0 (kommt automatisch über den TwoGG-Kit-Updater) noch nicht hat, bekommt
für Werkstatt und Tierheim weiter die Chat-Menüs mit klickbaren Texten wie bisher (siehe unten) und für die Zeit das
Chat-Angebot der Farmwelt (`farmwelt zeitkaufen anbieten`). Der Server erkennt das selbst – die Befehle im Dialog
bleiben dieselben.

##### Werkstatt

Brandt repariert beschädigte **Werkzeuge, Waffen und Rüstungsteile** – alles mit Haltbarkeit. Nach **einer Stunde
echter Zeit** ist das Teil wie neu: volle Haltbarkeit, Verzauberungen, Name und alles andere bleiben genau so, und
anders als am Amboss steigen die Reparaturkosten nicht.

- **Links** stehen alle beschädigten Teile aus dem Inventar (nicht nur die Hand, auch angezogene Rüstung) mit
  Abnutzung, „verzaubert“ und Preis. Teil anklicken, dann **Konto · 4,1 WLC**, **Bar** (wenn Bargeld erlaubt ist) oder
  **Werkstattmarke (n)** (wenn man Marken hat). Das Teil verschwindet aus dem Inventar und liegt sicher in der Werkstatt
  (auch über Neustarts). Hat sich das Teil zwischen Anzeige und Klick verändert (z. B. weiter abgenutzt), bucht Brandt
  nichts ab: „Das Teil hat sich inzwischen verändert – schau dir den neuen Preis an.“
- **Rechts** die Aufträge (**höchstens 3**, fertige, nicht abgeholte zählen mit) mit Restzeit, die im Fenster
  weiterläuft. Ist etwas fertig, erscheint **Abholen** – legt alle fertigen Teile ins Inventar; ist es voll, bleibt der
  Rest bei Brandt (es fällt nichts auf den Boden).
- **Fertig-Meldung** im Chat: „Brandt: Deine Spitzhacke ist fertig – hol sie im Materiallager ab.“ (offline: beim nächsten
  Login).

**Preis (seit 0.7.0 halbiert):** Grundgebühr nach Material (Holz, Stein, Leder, Gold 0,5 WLC · Kupfer 0,75 · Eisen,
Kette 1 · Diamant 2 · Netherit 3 · Sonstiges 1) plus bis zu einmal die Grundgebühr je nach Abnutzung, verzaubert
+ 25 %. **Flüche zählen nicht** als Verzauberung (eine Spitzhacke nur mit Fluch des Verschwindens ist nicht
„verzaubert“). Beispiele: Diamantspitzhacke 65 % abgenutzt **3,3 WLC**, verzaubert **4,1 WLC**; völlig abgenutztes,
verzaubertes Netherit-Schwert **7,5 WLC**; halb abgenutzte Eisenspitzhacke **1,5 WLC**.

**Werkstattmarken:** Wer an der Stechuhr eine Schicht leistet (Mindestschicht des Tages erreicht), bekommt dafür
einmal je Schichttag eine Werkstattmarke („ST-7: Schicht geleistet. Brandt hat dir eine Werkstattmarke
gutgeschrieben.“, TwoGG Icebreaker ab 1.41.10.s1). Jede Marke macht einen Auftrag gratis, die Wartezeit bleibt eine
Stunde. Marken sind ein Guthaben bei Brandt (kein Gegenstand) – sie können nicht verloren gehen oder gestohlen werden,
sind aber auch nicht übertragbar.

##### Farmwelt-Zeit

Wer länger in der Farmwelt bleiben will, kauft bei Brandt Zusatzzeit (TwoGG Farmwelt: z. B. **+60 Min für 25 WLC,
einmal pro Woche, gilt bis 05:00 Uhr**). Der Reiter zeigt das Angebot, die heute noch übrige Zeit, warum gerade nicht
gekauft werden kann und Hinweise der Farmwelt; **Kaufen** bucht ab. Preis, Menge und Regeln legt die Farmwelt fest.
Läuft die Farmwelt nicht (Mod fehlt), steht dort „Farmwelt nicht verfügbar“.

##### Tierheim

Bei Brandt warten Tiere auf ein Zuhause: **Katze** (20 WLC), **Hund** (30), **Papagei** (20), **Axolotl** (20),
**Frosch** (15) und **Hase** (15). **Eine Adoption pro Woche** (die Woche beginnt Montag 05:00), **höchstens 3 lebende
Haustiere**.

1. Oben: deine Haustiere („Deine Haustiere: 1/3 · Mieze (Katze, schwarz)“) und ob diese Woche noch eine Adoption frei
   ist (sonst „nächste Adoption ab Montag, 7.12., 05:00 Uhr“ – dann sind die Tiere ausgegraut).
2. **Tier anklicken** (Kachel mit Preis), dann das **Aussehen**: Katze 11 Fellarten, Hund 9, Papagei 5, Axolotl 5,
   Frosch 3, Hase 6. Rechts daneben zeigt ein Kasten das Tier im gewählten Aussehen (es schaut zur Maus).
   **Andere Tierart** führt zurück.
3. **Namen ins Feld tippen** – höchstens 24 Zeichen: Buchstaben (auch Umlaute), Ziffern, Leerzeichen, `-` und `'`.
   Darunter steht die Zusammenfassung („Eine Katze, schwarz, namens „Mieze“ – 20 WLC.“) oder was am Namen nicht passt.
4. **Konto** oder **Bar** – das Tier erscheint **direkt neben dir** auf freiem Boden:
   - **Katze, Hund, Papagei** sind gezähmt und gehören dir: sie folgen dir, Rechtsklick lässt sie sitzen.
   - **Frosch und Hase** kommen **an der Leine** (die Leine gibt es gratis dazu – abnehmen lässt sie als Item fallen).
   - Der **Axolotl** kommt **im Eimer** ins Inventar (an Land trocknet er aus) – ins Wasser kippen. Ohne freien
     Inventarplatz bietet Brandt ihn nicht an.
   Steht man eingemauert oder im Wasser, sagt Brandt „Hier ist kein Platz …“ – es wird nichts abgebucht. Sollte das
   Tier trotzdem nicht erscheinen, bekommst du das Geld sofort zurück.

Der Server prüft beim Bezahlen alles noch einmal (Tier, Aussehen, Name, Wochen- und Tierlimit, Abstand zu Brandt,
Preis). **Schutz:** Andere Spieler können deine Haustiere nicht verletzen, anleinen, reiten oder einfangen – du selbst
schon. **Stirbt** ein Haustier, wird es aus deiner Liste gestrichen („Dein Haustier Quaki ist gestorben. Du hast jetzt
2/3 Haustiere.“) – dann ist wieder Platz.

#### Werkstatt und Tierheim im Chat (Clients vor 0.7.0)

Ohne das Client-Update laufen Werkstatt und Tierheim weiter über klickbare Texte im Chat (wie in 0.6.1.s1/.s2):

- **Werkstatt:** `markt werkstatt oeffnen {player}` zeigt Brandts Übersicht mit **[Abgeben]**, **[Abholen]**,
  **[Aktualisieren]**. Teil in die **Haupthand**, **[Abgeben]** (oder `/werkstatt abgeben`) nennt den Preis
  („Diamantspitzhacke, zu 45 % abgenutzt, verzaubert. Reparatur 3,6 WLC, fertig in 60 Min.“), dann **[Abgeben – … zahlen]**
  / **[bar]** / **[Abbrechen]**, mit Marke „Werkstattmarke einlösen? [Ja] [Nein, zahlen]“. Wechselt man nach dem
  Angebot das Teil in der Hand, gilt der alte Knopf nicht mehr. `/werkstatt abholen` holt Fertiges ab, `/werkstatt`
  zeigt die Übersicht überall.
- **Tierheim:** `markt tierheim oeffnen {player}` zeigt die Tiere als Knöpfe **[Katze – 20 WLC] …** → Aussehen →
  **[Namen eingeben]** schreibt `/tierheim name <schlüssel> ` in die Chatzeile, Namen dahinter tippen, Enter → „Eine
  Katze, schwarz, namens „Mieze“ – 20 WLC. **[Konto] [bar] [Anderer Name] [Abbrechen]**“. Die Knöpfe gelten je Schritt
  **2 Minuten** und nur in der Nähe von Brandt; jeder Knopf zum Bezahlen gilt **nur einmal**. `/tierheim` zeigt die
  Übersicht überall.

Abgeben, Abholen und Adoptieren gehen auch hier nur bei Brandt (höchstens 8 Blöcke von der Stelle, an der er
angesprochen wurde; nach dem Abmelden oder einem Neustart erneut ansprechen).

#### Eigene Läden mit Lager

Einrichten per Datei (`config/twogg-markt/<datei>.json`, Beispiel `beispiele/materiallager.json`) und
`/markt laden import <laden> <datei>` – unbekannte Items (z. B. falsche Mod-IDs) werden gemeldet und übersprungen,
Waren mit gleicher Vorlage ersetzt (Bestand bleibt). Oder einzeln mit der Ware in der Hand:
`/markt laden ware <laden> <preis> <einheit> <lagerplatz> <soll>`. Items mit Daten (Verzauberungsbücher …) gelten
nur genau so; einfache Items nach Art.

### Auftragsbrett

| Seite | Inhalt |
|---|---|
| **Aufträge** | Marktaufträge und Aufträge anderer Spieler: Titel, Belohnung, „n× Item · dabei x · noch y von z“. **Liefern** nimmt die Items und zahlt die Belohnung aufs Konto. Jeder kann jeden Marktauftrag einmal erledigen, solange Plätze frei sind. Eigene Aufträge zeigen **Zurückziehen**. |
| **Aushängen** | Ware in die Hand nehmen, Stück, Belohnung und optional einen Titel eintragen, Konto/Bar, **Auftrag aushängen**. Die Belohnung wird sofort abgebucht und hinterlegt. Höchstens `jobs.maxPerPlayer` (3) Aufträge, Belohnung bis `jobs.maxReward` (200). |
| **Abholfach** | Ware, die jemand für die eigenen Aufträge geliefert hat. **Alles abholen** legt sie ins Inventar. |

- Marktaufträge wechseln alle `jobs.refreshMinutes` (24 Stunden), es hängen `jobs.active` (4) gleichzeitig. Seit
  0.6.0 gibt es **keine Beispielaufträge** mehr: Marktaufträge erscheinen nur, wenn Admins Vorlagen in `jobs.pool`
  eintragen. Sonst hängen am Brett nur die Aufträge der Spieler.
- Spieleraufträge laufen nach `jobs.playerJobHours` (72 Stunden) ab; Zurückziehen oder Ablauf zahlt die Belohnung
  zurück (offline: beim nächsten Login).
- Geliefert werden unbeschädigte Stapel mit der richtigen Item-ID; Daten wie Namen sind egal. Was geliefert wird,
  landet unverändert im Abholfach.

### Räumdienst

In **Räumzonen** zahlt der Markt fürs Schneeschippen: Jede abgebaute Schneeschicht oder jeder Schneeblock zählt, nach
`snow.blocksPerPay` (8) Blöcken gibt es `snow.pay` (0,1), höchstens `snow.dailyMax` (3) pro Tag. Über der Hotbar steht
der Zähler. Nur im Überlebensmodus. Selbst gesetzter Schnee zählt nicht. Für die Event-Bestenliste zählen seit
0.7.1.s1 nur Schneeschichten (keine Schneeblöcke) und nur, solange der Tageslohn noch nicht voll ist. Nachschub kommt durch Schneefall
(`/weather`, Schneebiome); Schnee häuft sich laut Spielregel `snowAccumulationHeight` an.

### Vorgemerkte Beträge

Kann der Markt nicht auszahlen (Spieler offline oder ohne aktiven Charakter), merkt er den Betrag vor und zahlt ihn
beim nächsten Login oder beim Öffnen eines Markt-Fensters aus. Die Fußzeile der Fenster zeigt „vorgemerkt …“.

### Hologramme

Über jedem Stand schwebt eine Schrift: Name, „frei“ mit Miete und Kaufpreis bzw. „Stand von …“, **GEÖFFNET**/**GESCHLOSSEN**,
Beschreibung und Zahl der Angebote. Während des Events steht dort auch die Zahl der Stimmen. Die Hologramme aktualisieren
sich alle 5 Sekunden (Öffnen/Schließen sofort) und sind für alle sichtbar, auch ohne Mod. Ausschalten: Regel „Hologramme“.

## Weihnachtsmarkt-Event

### Ablauf

| Phase | Was passiert |
|---|---|
| geschlossen | Stände lassen sich mieten. Mit `event.onlyDuringEvent` verkaufen Theken, Ankauf und Auftragsbrett nur im Event. |
| Ankündigung | Bei festen Öffnungszeiten 15, 5 und 1 Minute vorher im Chat |
| **Eröffnung** | Titel „Weihnachtsmarkt – ist eröffnet!“, Glocken, Bossbar, Schneefall; 60 Sekunden |
| **geöffnet** | Bossbar mit Restzeit, Weihnachtslieder (Glockenspiel) und Atmos-Stimmung im Marktgelände, Losbude mit Wichteln, Geschenkesuche, Abstimmung; 5 Minuten vor Schluss eine Erinnerung |
| **Siegerehrung** | Losziehung, Wichtelgeschenke werden verteilt, Preise je Kategorie, Ergebnisse im Chat und auf der Tafel, Feuerwerk; 90 Sekunden, dann schließt der Markt |

Gestartet wird per `/markt event start [minuten]`, in der Marktverwaltung (Seite **Event**) oder automatisch nach
`event.schedule`. Jedes Fenster der Öffnungszeiten startet nur einmal (auch wenn ein Admin es vorher beendet).

### Mitmachen

| Aktion | Wie |
|---|---|
| **Losbude** | Lose kaufen (0,5 WLC = 5 €, höchstens 10). Bei der Siegerehrung werden 80 % des Topfs ausgeschüttet: 50 / 30 / 20 % an drei verschiedene Gewinner, Chance je nach Zahl der Lose. Der Rest bleibt beim Markt (wird vernichtet). |
| **Wichteln** (Losbude, Seite „Wichteln“) | Den Stapel in der Hand abgeben (einer pro Spieler, zurücknehmen bis zur Siegerehrung). Bei der Siegerehrung bekommt jeder ein fremdes Geschenk ins Abholfach (abholen an der Losbude oder am Auftragsbrett). |
| **Geschenkesuche** | Admins verstecken „Versteckte Geschenke“. Rechtsklick: 0,5 WLC, einmal pro Geschenk und Spieler und Event. Zählt für die Bestenliste. |
| **Adventskalender** | 1.–24. Dezember ein Türchen pro Tag und Spieler (Coins und/oder Items laut `event.adventDays`, Admins bearbeiten die Inhalte in der Marktverwaltung, Seite **Advent**). Läuft unabhängig vom Event. Verpasste Tage bleiben zu. |
| **Abstimmen** | „★ Für diesen Stand stimmen“ in der Standübersicht oder „★ Abstimmen“ an der Theke. Eine Stimme pro Spieler, umentscheiden geht, nicht für den eigenen Stand. |

**Losbude im Detail** (aus dem Code geprüft, 0.6.1): Lose gibt es nur, solange das Event läuft (Eröffnung und
„geöffnet“), nicht davor und nicht während der Siegerehrung. Preis `event.ticketPrice` in € zum Kurs der Bank
(aufgerundet auf 0,1 Coin), höchstens `event.maxTickets` pro Spieler und Event. Der Kaufpreis wandert in den Topf.
Gezogen wird bei der Siegerehrung (automatisch am Ende der Öffnungszeit oder mit `/markt event stop`): bis zu so vielen
verschiedenen Gewinnern, wie `event.lotteryShares` Plätze hat, gewichtet nach Losen; ausgeschüttet werden
`event.potPayoutPercent` des Topfs, aufgeteilt nach `lotteryShares`. Gibt es weniger Teilnehmer als Plätze, verfallen
die Anteile der leeren Plätze; der Rest des Topfs wird vernichtet. Gewinner offline → Gutschrift beim nächsten Login.
`/markt event abbrechen` zieht nicht: Jeder bekommt seine Lose zum **aktuellen** Lospreis zurück (höchstens den Topf),
Wichtelgeschenke gehen ins Abholfach. Ein Neustart ändert nichts: Lose, Topf und Phase stehen in den Weltdaten; ist die
Öffnungszeit beim Start schon vorbei, läuft die Siegerehrung gleich nach dem Start (Gewinne für Offline-Spieler werden
vorgemerkt). Lose werden seit 0.6.1 sofort gespeichert. Ein neues Event leert Lose und Topf.

### Bestenliste und Preise

Kategorien: **Schönster Stand** (Stimmen, Preis an den Besitzer), **Bester Umsatz** (Verkäufe an der eigenen Theke),
**Fleißigste Helfer** (erledigte Aufträge), **Räumdienst** (geräumte Schneeschichten), **Geschenkesuche**. Gezählt
wird nur während des Events.

Fair zählen (seit 0.7.0.s1), damit zwei Spieler sich nicht gegenseitig nach oben schieben:

- **Bester Umsatz:** Die Käufe eines Käufers bei einem Verkäufer zählen pro Eventtag zusammen höchstens bis
  `event.saleCapPerPair` (**20 WLC**, seit 0.7.1.s1; vorher zählte der erste Kauf mit vollem Betrag). Was darüber liegt,
  wird normal bezahlt und landet in der Kasse, zählt an diesem Tag aber nicht mehr für die Bestenliste. Viele
  verschiedene Kunden zählen also, Scheinkäufe hin und her nur bis zum Deckel.
- **Räumdienst:** nur Schneeschichten, und nur solange der Räumdienst zahlt (`snow.dailyMax` je Tag) – seit 0.7.1.s1.
- **Fleißigste Helfer:** Ein Auftrag zählt nur mit mindestens **1 WLC** Belohnung und nie der eigene. Von
  Spieleraufträgen zählt höchstens **einer je Auftraggeber und Lieferant pro Eventtag**; Marktaufträge (ab 1 WLC)
  zählen immer.
- Eventtag = Kalendertag (Serverzeit) innerhalb des laufenden Events. Platz 1–3 bekommen `event.prizes` (10 / 5 / 2,5 WLC). Wer offline ist, bekommt den
Preis beim nächsten Login. Die Seite **Event** in `/markt` zeigt Restzeit, Öffnungszeiten, eigene Lose, Stimme,
Wichtelgeschenk und die Bestenlisten (Pfeile blättern); nach dem Event das letzte Ergebnis.

Die **Bestenliste-Tafel** (`/markt event tafel hier`) ist ein Hologramm, das alle 10 Sekunden die Kategorie wechselt
und nach dem Event die Ergebnisse zeigt.

### Atmosphäre

- **Marktgelände** (`/markt gelaende setzen` mit Planer-Auswahl): Nur dort laufen Musik und Atmos-Stimmung (plus
  8 Blöcke Rand). Ohne Gelände gilt der ganze Server.
- **Musik:** O Tannenbaum, Stille Nacht, Jingle Bells als Glockenspiel (gemeinfrei), mit Pausen. Lautstärke über die
  Klangkategorie „Musikblöcke/Plattenspieler“ des Spielers.
- **TwoGG Atmos** (optional): Preset `event.atmosPreset` (Standard `draussen_klar`) im Gelände.
- **Schneefall** während des Events, **Feuerwerk** bei der Siegerehrung (über dem Siegerstand und im Gelände).

## Für Admins (OP-Stufe 2)

### Stände einzeichnen

1. `/markt planer` (oder Kreativ-Tab „TwoGG Markt“). Linksklick auf einen Block = Ecke 1, Rechtsklick = Ecke 2. Die
   Ecken gehören zum Stand, also vom Boden bis unters Dach auswählen. Über der Hotbar steht die Größe und ob sich die
   Auswahl mit einem Stand überschneidet.
2. Mit dem Planer in der Hand sieht man alle Stände (Farbe = Status), Räumzonen (hellblau) und die Auswahl (weiß).
3. `/markt stand hoch <n>` oder „+1 hoch“/„+4 hoch“ in der Verwaltung erweitert die Auswahl nach oben.
4. „Stand anlegen“ (Seite **Neu**) oder `/markt stand neu <Name>`. Höchstens `stalls.maxVolume` Blöcke, keine
   Überschneidung mit anderen Ständen. Der Leerzustand wird gesichert (siehe KONFIGURATION).
5. Ein **Standschild** vor oder in den Stand stellen (bis 3 Blöcke daneben wird es dem nächsten Stand zugeordnet).

### Marktverwaltung

`/markt admin` oder die Kachel **Markt** in der TwoGG Toolbox. Der Server prüft bei jeder Aktion die Rechte.

| Seite | Inhalt |
|---|---|
| **Stände** | Liste; rechts Name, Beschreibung, Miete (€/Zeitraum), Kauf (€), Voraus (max. Zeiträume) → **Speichern**. **Art** schaltet Miete + Kauf → nur Miete → nur Kauf → gesperrt. **Hin** (Teleport), **Zeigen** (Umriss 15 s), **Sichern** (Leerzustand neu), **Reset** (auf Leerzustand), **Räumen** (Besitzer raus, Kasse an ihn), **+1 Zeitraum gratis**, **Stand löschen**. Endgültige Knöpfe brauchen einen zweiten Klick. |
| **Neu** | Auswahl (Ecken, Größe, Überschneidung), Name, Miete und Kauf in € (leer = 15 € / 400 €), **Stand anlegen**, **Als Räumzone**, Auswahl erweitern oder löschen |
| **Ankauf** | Posten wählen → Preis (Coins pro Bündel), Bündel (Stück), Bedarf (Bündel pro Tag) → **Ändern** / **Entfernen**. **Neu aus Hand** legt einen Posten für das Item in der Hand an. |
| **Aufträge** | Alle Aufträge (★ = von Spielern). **Neue Marktaufträge** würfelt neu aus `jobs.pool` (seit 0.6.0 anfangs leer), **Auftrag entfernen** (Spieleraufträge: Belohnung geht zurück) |
| **Räumzonen** | Liste, **Zone löschen** |
| **Event** | Start (Minuten), Siegerehrung jetzt, Abbrechen (Lose und Geschenke zurück), Gelände setzen/weg, Tafel hier/weg, Schalter Musik, Bossbar, Handel nur im Event, Schneefall, Feuerwerk, Atmos-Preset |
| **Advent** (seit 0.6.0) | Türchen 1–24 links; rechts Inhalt, **Coins** und **Text** → **Speichern**. **Item aus der Hand** legt den Stapel in der Hand (Anzahl und alle Daten wie Namen oder Verzauberungen) ins Türchen, **Item entfernen** lässt nur die Coins, **Vorlage** setzt das Türchen auf die Standardwerte zurück, **Alle neu öffnen** vergisst, wer schon geöffnet hat (das heutige Türchen geht dann für alle noch einmal auf). Gespeichert in `markt.json` (`event.adventDays`). |
| **Regeln** | Schalter und Zahlen aus `markt.json`, sofort gespeichert. **Werte 1/2** blättert, **Neu laden** liest die Datei neu. |

### Befehle

| Befehl | Recht | Wirkung |
|---|---|---|
| `/markt` | alle | Standübersicht |
| `/markt zeigen` | alle | Umrisse 30 Sekunden |
| `/markt handbuch` | alle | Markt-Handbuch ins Inventar |
| `/markt helfer add <spieler>` / `entfernen <name>` | alle (Besitzer) | Helfer im eigenen Stand |
| `/markt admin` | OP 2 | Marktverwaltung |
| `/markt planer` | OP 2 | Marktplaner ins Inventar |
| `/markt stand neu <name>` | OP 2 | Stand aus der Auswahl |
| `/markt stand hoch <blöcke>` | OP 2 | Auswahl nach oben erweitern |
| `/markt stand liste` / `info <id>` | OP 2 | Übersicht im Chat |
| `/markt stand miete <id> <€>` / `kaufpreis <id> <€>` | OP 2 | Preise |
| `/markt stand vorausmiete <id> <zeiträume>` | OP 2 | Höchstens so viele Zeiträume im Voraus |
| `/markt stand art <id> miete\|kauf\|beides\|gesperrt` | OP 2 | Art |
| `/markt stand beschreibung <id> <text>` | OP 2 | Text für Spieler |
| `/markt stand vergeben <id> <spieler> [zeiträume]` | OP 2 | Kostenlos vergeben: mit Zeiträumen als Miete, ohne als Kauf |
| `/markt stand raeumen <id>` | OP 2 | Besitzer entfernen, Kasse an ihn |
| `/markt stand sichern <id>` / `zuruecksetzen <id>` | OP 2 | Leerzustand sichern / herstellen |
| `/markt stand tp <id>` / `loeschen <id>` | OP 2 | Teleport / Stand löschen |
| `/markt zone neu <name>` / `loeschen <id>` / `liste` | OP 2 | Räumzonen |
| `/markt auftraege neu` | OP 2 | Marktaufträge neu würfeln |
| `/markt event start [minuten]` / `stop` / `abbrechen` / `status` | OP 2 | Event starten, Siegerehrung jetzt, ohne Preise abbrechen, Stand |
| `/markt event tafel hier` / `weg` | OP 2 | Bestenliste-Hologramm |
| `/markt gelaende setzen` / `weg` | OP 2 | Marktgelände aus der Planer-Auswahl |
| `/markt laden neu <id> <name>` | OP 2 | Laden anlegen (ID: a–z, 0–9, _) |
| `/markt laden verkauf <id> <preis> [stück] [item]` | OP 2 | Ware verkaufen: Preis in Coins pro Kauf; ohne Item die Ware in der Hand (mit allen Daten) |
| `/markt laden ankauf <id> <preis> [stück] [tageslimit] [item]` | OP 2 | Ankauf: jedes unbeschädigte Item dieser Art, Preis pro Bündel, Tagesgrenze je Spieler (0 = keine) |
| `/markt laden info <id>` / `liste` | OP 2 | Zeilen mit IDs (v1, a2 …), verkauft/angekauft |
| `/markt laden entfernen <id> <zeile>` / `untertitel <id> <text>` | OP 2 | Zeile löschen / Untertitel im Fenster |
| `/markt laden auf <id>` / `zu <id>` / `loeschen <id>` | OP 2 | Öffnen / schließen / löschen |
| `/markt laden oeffnen <id> [spieler]` | OP 2, Konsole | Fenster für sich bzw. die Spieler öffnen (Storyteller: `{player}`) |
| `/markt laden ware <id> <preis> <einheit> <lager> <soll>` | OP 2 | Ware mit Lager aus der Hand (seit 0.5.0) |
| `/markt laden import <id> <datei>` | OP 2 | Warenliste aus `config/twogg-markt/<datei>.json` |
| `/markt laden bestand <id> <ware> <stück>` / `lieferung <id>` | OP 2 | Bestand setzen / sofort liefern (alle auf Soll) |
| `/markt laden lieferzeit <id> <TAG> <hh:mm>` | OP 2 | Wöchentliche Lieferung, z. B. `MONDAY 06:00` (Brandts Lager: in der Config, `lager.restockDay`/`restockTime`) |
| `/markt lager` | OP 2 | Brandts Lager: Waren, nächster Nachschub, unbekannte Items, Warnungen (seit 0.6.0) |
| `/markt lager abgleich` / `nachschub` | OP 2 | Mit `lager.items` abgleichen (wie bei `/markt reload`) / sofort bis zum Wochenbestand auffüllen |
| `/werkstatt` (= `liste`) | alle | Brandts Werkstatt: Aufträge, Marken, Knöpfe (seit 0.6.1.s1) |
| `/werkstatt abgeben` | alle | Teil in der Haupthand: Preis nennen, Knöpfe zum Bestätigen |
| `/werkstatt abgeben konto\|bar\|marke [kennung]` | alle, bei Brandt | Abgeben und bezahlen (Konto, bar oder Werkstattmarke); die Kennung setzen die Knöpfe (gleiches Teil wie im Angebot) |
| `/werkstatt abholen` | alle, bei Brandt | Fertige Teile ins Inventar (so viele, wie Platz ist) |
| `/markt werkstatt oeffnen [spieler]` | OP 2, Konsole | Brandts Fenster auf dem Reiter „Werkstatt“ öffnen (seit 0.7.0; Clients vor 0.7.0: Begrüßung und Übersicht im Chat), „bei Brandt“ für Abgeben/Abholen (Storyteller: `markt werkstatt oeffnen {player}`) |
| `/markt werkstatt admin liste` | OP 2 | Alle offenen Aufträge mit Spieler, Stand und Knöpfen [fertig] [zurückgeben] |
| `/markt werkstatt admin fertig <name>` | OP 2 | Alle Aufträge des Spielers sofort fertig (Meldung im nächsten Takt) |
| `/markt werkstatt admin zurueckgeben <name>` | OP 2 | Aufträge abbrechen: Teile unrepariert zurück (online mit Platz direkt ins Inventar, sonst zum Abholen), Gebühr aufs Konto (offline vorgemerkt), Marken zurück |
| `/markt werkstatt admin marken <name> <anzahl>` | OP 2 | Werkstattmarken eines Spielers setzen (Kulanz, Tests) |
| `/tierheim` (= `liste`) | alle | Brandts Tierheim: Haustiere, Wochenlimit, Tiere als Knöpfe (seit 0.6.1.s2) |
| `/tierheim art <art>` / `aussehen <art> <variante>` | alle (aussehen: bei Brandt) | Aussehen wählen / Tier vormerken und nach dem Namen fragen |
| `/tierheim name <schlüssel> <name>` | alle, bei Brandt | Name (die Chatzeile füllt [Namen eingeben] vor) |
| `/tierheim kaufen <schlüssel> konto\|bar` / `abbrechen [schlüssel]` | alle, bei Brandt | Bezahlen (Schlüssel aus dem Knopf, gilt einmal) / abbrechen |
| `/markt tierheim oeffnen [spieler]` | OP 2, Konsole | Brandts Fenster auf dem Reiter „Tierheim“ öffnen (seit 0.7.0; ältere Clients: Chat-Menü), „bei Brandt“ (Storyteller: `markt tierheim oeffnen {player}`) |
| `/markt zeit oeffnen [spieler]` | OP 2, Konsole | Seit 0.7.0: Brandts Fenster auf dem Reiter „Farmwelt-Zeit“ öffnen (Storyteller: `markt zeit oeffnen {player}`); ältere Clients bekommen das Chat-Angebot der Farmwelt (`farmwelt zeitkaufen anbieten <spieler>`) |
| `/markt tierheim admin liste [name]` | OP 2 | Alle Haustiere mit Kennung, Wochenstand, Knöpfen [Woche zurücksetzen] [streichen] |
| `/markt tierheim admin zuruecksetzen <name>` | OP 2 | Wochenlimit des Spielers freigeben |
| `/markt tierheim admin entfernen <name> <kennung\|tiername>` | OP 2 | Haustier aus der Liste streichen (z. B. verloren gegangen); das Tier selbst bleibt |
| `/markt advent` (= `liste`) | OP 2 | Alle 24 Türchen mit Inhalt (seit 0.6.0) |
| `/markt advent item <tag>` | OP 2 | Stapel in der Hand (mit Anzahl und Daten) als Inhalt |
| `/markt advent muenzen <tag> <coins>` / `text <tag> <text>` | OP 2 | Coins (0 = keine) / Text (`-` = ohne) |
| `/markt advent leeren <tag>` | OP 2 | Item entfernen (Coins bleiben) |
| `/markt advent standard <tag>\|alle` | OP 2 | Türchen auf die Vorlage zurücksetzen |
| `/markt advent zuruecksetzen <spieler>\|alle` | OP 2 | Geöffnete Türchen vergessen (heutiges Türchen geht wieder auf) |
| `/markt reload` / `speichern` | OP 2 | Einstellungen neu lesen / Weltdaten speichern |

Admins dürfen in allen Ständen bauen.

### Blöcke und Items

| Block/Item | Wer stellt auf | Abbauen |
|---|---|---|
| Verkaufstheke | Spieler im eigenen Stand | Besitzer und Helfer (Holz) |
| Standschild, Ankaufstelle, Auftragsbrett, Losbude, Adventskalender, Verstecktes Geschenk | Admins | nur im Kreativmodus (wie das Bankterminal) |
| Marktplaner | – | Item, nur für Admins nutzbar |

Platz beim Aufstellen: Die Blöcke zeigen mit der Vorderseite zum Spieler, der sie setzt. Theke (Markise),
Ankaufstelle (Preistafel), Auftragsbrett und Losbude (Dach) sind knapp zwei Blöcke hoch – darüber einen Block
freilassen; anklicken kann man den unteren Teil. Der **Adventskalender** ist ein Häuschen für die Wand: vor eine Wand
setzen (Rückseite an die Wand), er ist gut 1,5 Blöcke breit und 2 Blöcke hoch. Das **Geschenk** ist klein und lässt
sich gut in Ecken, unter Tannen oder neben Kisten verstecken.

Wichtelbaum und Lichterkette gab es nur in 0.2.0. Wurden sie schon gesetzt, verschwinden sie beim Laden der Welt
(Minecraft ersetzt unbekannte Blöcke durch Luft).

Es gibt keine Rezepte. Weitere Theken kaufen Spieler unter „Mein Stand“ (`shop.counterPrice`, 20 €).
