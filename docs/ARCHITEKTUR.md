# Architektur: TwoGG Markt

## Überblick

```
Client (src/client)                       Server (src/main)
┌─────────────────────────┐   Action   ┌──────────────────────────────────────────────┐
│ StallListScreen (market)│ ─────────► │ TwoggMarkt.handle → StallService / ShopService │
│ ShopScreen    (shop)    │            │   BuyerService / BoardService / AdminService   │
│ BuyerScreen   (buyer)   │ ◄───────── │        │ Sessions (Fenster, Block, Abstand)    │
│ BoardScreen   (board)   │    View    │        ▼                                       │
│ AdminScreen   (admin)   │            │ Pay ──► de.twogg.economy.api.Economy           │
└─────────────────────────┘            │ Protection (Fabric-Events)  SnowService        │
                                       │ Outlines (Partikel, Hinweise)  Snapshots (NBT) │
                                       │ MarktRuntime: MarktConfig + MarktData + Store  │
                                       └──────────────────────────────────────────────┘
```

Grundsatz wie bei der Economy: **Der Server entscheidet alles; der Client zeigt nur an und schickt Wünsche.**

Begriffe im Code: Ein Marktstand heißt im Modell `Plot` (auch `plot_*`-Aktionen, `plotAt`), im Dienst und in der
Config `stall`/`StallService`, in Texten für Spieler „Stand“ – gemeint ist dasselbe. Neuer Code nimmt `Plot`. Die
Verkaufstheke eines Stands ist `ShopService`/`ShopScreen` (Fenster „shop“); „Laden“ (`LadenService`) ist immer ein
NPC-Laden wie Brandts Lager.

## Pakete

```
de.twogg.markt
├── TwoggMarkt            ModInitializer: Inhalte, Pakete, Schutz, Events, Befehle; verteilt Aktionen nach Fenster (net/Screens)
├── MarktRuntime          laufender Zustand, Takt (10/20/100/600 Ticks), Speichern, Tageswechsel, Kurs/Format aus der Economy
├── core/                 ohne Minecraft, getestet in src/test
│   ├── Box               Quader in einer Dimension (contains, intersects, Größe)
│   ├── Plot, Offer       Stand mit Status, Besitzer, Helfern, Angeboten, Kasse
│   ├── Job               Auftrag (Markt oder Spieler)
│   ├── MarktConfig       Einstellungen (Gson-Felder) + Weihnachtsmarkt-Vorlage
│   ├── MarktConfigCheck  alte Einstellungen hochziehen (migrate), Fehler reparieren (sanitize), fehlende Schlüssel
│   ├── MarktDefaults     Vorlagen: Winterland-Werte, Brandts Lager, alte Beispielaufträge
│   ├── LagerConfig, LagerItem        Brandts Lager: Laden und Warenliste aus der Config
│   ├── WerkstattConfig, TierheimConfig  Einstellungen von Brandts Werkstatt und Tierheim
│   ├── MarktData         Weltdaten + sanitize/migrate, Hilfen (plotAt, zoneAt, addPending)
│   ├── MarktEvent        Event-Zustand (Phase, Statistik, Stimmen, Lose, Wichtelgeschenke, Ergebnisse)
│   ├── Schedule          Öffnungszeiten parsen, aktives und nächstes Fenster
│   ├── Laden, StockMath  Server-Laden, Preise nach Bestand (keine Geldpumpe), getestet in StockMathTest/LagerTest
│   ├── Restock           Wöchentlicher Nachschub (Termin in der Zeitzone, Sommer-/Winterzeit, auffüllen bis Soll)
│   ├── LagerCheck        Ankaufstelle zahlt nie mehr, als Brandt mindestens verlangt
│   ├── Werkstatt         Brandts Werkstatt: Kunde (Marken, Aufträge), Auftrag, Material, Gebühr, Limit, Restzeit
│   ├── Tierheim          Brandts Tierheim: Arten, Aussehen, Namen, Wochen- und Tierlimit (Regeln ohne Minecraft)
│   ├── Fit               passt gekaufte Ware ins Inventar (wie viele Käufe)
│   ├── Throttle          Mindestabstand zwischen zwei Aktionen je Spieler
│   ├── Uuids             UUID-Hilfen für gespeicherte Spieler-Schlüssel
│   ├── Melodies          gemeinfreie Lieder als Notenblock-Notenfolgen
│   └── MarketMath        €→Coins, Mietzeiträume, Erstattung, Gebühr, Ankaufpreis, Abklingen, Ziehen, Losziehung,
│                         Wichtel-Zuordnung (niemand bekommt sein eigenes), Rangliste, Format
├── data/
│   ├── Store             JSON lesen/schreiben (atomar), kaputte Weltdaten wegsichern, Kopien vor Umstellungen
│   └── Stacks            ItemStack ↔ JSON über ItemStack.CODEC (mit Registry-Kontext)
├── content/
│   ├── ModContent        Blöcke (Theke, Standschild, Ankauf, Auftragsbrett, Losbude, Adventskalender, Geschenk),
│   │                     Item market_planner, Kreativ-Tab
│   ├── MarktBlock        drehbarer Block, Rechtsklick → Service
│   ├── BoardBlock, BoardTopBlock  Auftragsbrett mit unsichtbarem Aufsatz für die obere Hälfte
│   ├── PlannerItem       Rechtsklick = Ecke 2 (Ecke 1 über AttackBlockCallback)
│   ├── TierAussehen      Tierheim-Art und -Variante → Minecraft-Tier (Server und Vorschau)
│   └── guide/
│       ├── GuideBook     Item Markt-Handbuch, Werte für die Platzhalter (Rechtsklick ruft GuideService.open)
│       └── HandbookLayout  Seitenaufteilung des Handbuchs (ohne Minecraft, getestet)
├── api/MarktWerkstatt     öffentliche Schnittstelle: Werkstattmarke gutschreiben (TwoGG Icebreaker per Reflection)
├── mixin/                DisplayAccessor/TextDisplayAccessor (Hologramme), PlayerListAccessor (Werkstatt),
│                         AxolotlBucketMixin (Tierheim-Tags im Eimer), HopperBlockEntityMixin (Trichter an der Standgrenze)
├── compat/AtmosCompat    TwoGG Atmos per Reflection (optional)
├── compat/FarmweltCompat TwoGG Farmwelt per Reflection (optional): TimeShop.statusJson/buyJson für den Reiter „Farmwelt-Zeit“
├── net/
│   ├── Payloads          twogg_markt:view (S2C), twogg_markt:action (C2S), JSON bis 262 144 Zeichen;
│   │                     twogg_markt:caps (S2C) nur als Erkennungszeichen für Brandts Reiter
│   ├── Screens           Kennungen der Fenster (market, shop, buyer, laden, board, admin, lottery, advent, handbuch)
│   └── Views             View (ein Typ für alle Fenster, Feld screen), Zeilen-Klassen, Action
└── server/
    ├── Verbindungen      Betreten/Verlassen: alles je Spieler an einer Stelle (jede Karte nach UUID steht in leave)
    ├── Sessions          offenes Fenster pro Spieler (+ Block, Dimension, ≤ 8 Blöcke), Drosseln für Ansichten und Aktionen
    ├── Send              Kopf jeder Ansicht (Konto, Bargeld, Kurs, vorgemerkt), Versand
    ├── Result            Ausgang einer Fensteraktion: Meldung, Fehler ja/nein, Seite
    ├── Pay               charge (Konto/bar), payout (sonst vormerken), later, settle
    ├── Inv               Items zählen, nehmen, geben; Lagerkisten eines Stands; Platz im Inventar
    ├── StallService      Fenster „market“: mieten/kaufen/kündigen/Kasse/Helfer/Theke kaufen, Stand öffnen/schließen
    ├── StallAblauf       Ablauf der Stände: Übernahme durch den Markt, Rückgabe, Warnungen vor Ablauf und beim Login
    ├── ShopService       Fenster „shop“ (Theke), Angebote, Kauf aus den Lagerkisten des Stands
    ├── BuyerService      Fenster „buyer“, Ankauf mit fallendem Preis, Abklingen
    ├── BoardService      Fenster „board“, Marktaufträge ziehen, liefern, aushängen, Ablauf; Abholfach (auch für die Losbude)
    ├── SnowService       Räumdienst (Abbau-Event), gesetzter Schnee zählt nicht
    ├── Protection        Bauschutz in Ständen über Fabric-Events; abgelehnt → Inventar neu an den Client
    ├── Outlines          Umriss-Partikel, Hinweis beim Betreten
    ├── Selections        Planer-Auswahl pro Admin (im Speicher, vergessen beim Verlassen)
    ├── Snapshots         Leerzustand sichern/herstellen
    ├── Holograms         TextDisplays über Ständen und Bestenliste-Tafel, Aufräumen verwaister beim Laden
    ├── EventService      Phasen, Öffnungszeiten, Bossbar, Musik, Atmos, Statistik, Abstimmung
    ├── EventAnzeige      Event-Daten fürs Fenster, Bestenlisten, Text der Tafel
    ├── EventFinale       Siegerehrung: Losbude, Wichteln, Wettbewerbe, Feuerwerk
    ├── ActivityService   Fenster „lottery“ (Lose und Wichteln) und „advent“; versteckte Geschenke
    ├── GuideService      Markt-Handbuch: beim ersten Betreten verteilen, Ansicht beim Rechtsklick schicken
    ├── Levels            Dimension aus ID
    ├── LadenService      Fenster „laden“: Kauf/Verkauf an festen Zeilen und Waren mit Lager, Lieferungen
    ├── LadenVerwaltung   Läden verwalten: anlegen, Zeilen aus der Hand, Waren mit Lager, Import aus Datei
    ├── LagerService      Brandts Lager: Abgleich mit lager.items der Config (Start, /markt reload)
    ├── BrandtService     Brandts Fenster: Reiter Werkstatt/Farmwelt-Zeit/Tierheim an der Laden-Ansicht,
    │                     Aktionen repair/pickup/zeit_buy/pet_buy, Client-Erkennung (caps), Chat-Weg für alte Clients
    ├── Reply             Antwortziel der Werkstatt/Tierheim-Dienste: Chat oder Fußzeile des Fensters (Erfolge auch im Chat)
    ├── WerkstattService  Brandts Werkstatt: Fenster-Daten, Abgeben aus beliebigem Inventarplatz (mit Kennung), Abholen,
    │                     Takt (Fertigmeldungen), Marken
    ├── WerkstattTexte    Chat-Texte der Werkstatt (Menü für alte Clients, /werkstatt, Fertigmeldung)
    ├── WerkstattAdmin    /markt werkstatt admin …
    ├── TierheimService   Brandts Tierheim: Fenster-Daten und Kauf (alles neu geprüft), Chat-Menü mit Einmal-Schlüsseln
    ├── TierheimTiere     Haustiere in der Welt: erzeugen, Platz suchen, Eimer, Schutz vor Fremden, Tod
    ├── TierheimTexte     Chat-Texte des Tierheims
    ├── TierheimAdmin     /markt tierheim admin …
    ├── AdminService      Fenster „admin“: Ansicht, Rechteprüfung, Verteilung der Admin-Aktionen (auch für /markt-Befehle)
    ├── AdminAktionen     die Admin-Aktionen nach Bereichen (Stände, Zonen, Ankauf, Aufträge, Event, Advent)
    ├── CommandSupport    gemeinsame Befehlshilfen: Spieler aus dem Befehl, Admin-Aktion ausführen, Antwort
    ├── MarktCommands     /markt …
    ├── LadenCommands     /markt laden … und /markt lager …
    └── BrandtCommands    /werkstatt, /tierheim, /markt werkstatt|tierheim|zeit …
de.twogg.markt.client     (src/client)
├── TwoggMarktClient      Empfänger, Toolbox-Kachel „Markt“ (adminOnly)
├── MarktScreens          verteilt eine Ansicht auf das passende Fenster (aktualisieren oder öffnen)
├── MarktScreen           Basis: Felder mit Einheit, Blättern, Bestätigungs-Knopf
├── StallListScreen, ShopScreen, BuyerScreen, BoardScreen, ActivityScreen, AdminScreen, LadenScreen
├── TierVorschau          Tiermodell im Tierheim-Reiter
└── HandbookScreen        Markt-Handbuch als Buch mit Doppelseiten
```

## Geldfluss

Der Markt bucht **nur über die öffentliche Economy-API** (`Economy.charge`, `chargeCash`, `pay`, `giveCash`). Da die
API kein Konto-zu-Konto zwischen beliebigen (auch offline) Spielern kennt, hält der Markt Beträge dazwischen selbst:

| Vorgang | Economy | Markt |
|---|---|---|
| Kunde kauft an der Theke | `charge`/`chargeCash` (vernichtet) | `plot.till += Preis − Gebühr` |
| Besitzer leert die Kasse | `pay`/`giveCash` (neu) | `till = 0` |
| Spieler hängt Auftrag aus | `charge` | Belohnung im Auftrag |
| Jemand liefert | `pay` an den Lieferanten | Ware ins Abholfach |
| Auszahlung klappt nicht (offline, kein Charakter) | – | `pending[uuid]`, gezahlt bei Login/Fenster |

Netto bleibt die Geldmenge gleich (bis auf Marktgebühr, Erstattungsabschläge und Mieten, die Geld vernichten, sowie
Ankauf, Aufträge und Räumdienst, die neues Geld schaffen). Das passt zum Wertkurs der Economy: Mieten und Gebühren
stützen den Kurs, Nebenverdienste drücken ihn leicht.

## Netzwerk

| ID | Richtung | Inhalt |
|---|---|---|
| `twogg_markt:view` | S→C | `Views.View`, `screen` = eine Kennung aus `net/Screens` (`market` / `shop` / `buyer` / `laden` / `board` / `admin` / `lottery` / `advent` / `handbuch`). Ist dasselbe Fenster (gleicher Stand) offen, wird es aktualisiert, sonst geöffnet. |
| `twogg_markt:action` | C→S | `Views.Action`: `a`, `screen`, `plot`, `id`, `text`, `name`, `count`, `amount` (Zehntel), `value`, `cash`, `flag` |
| `twogg_markt:caps` | S→C | Seit 0.7.0, nie verschickt: Nur Clients ab 0.7.0 melden einen Empfänger an. `ServerPlayNetworking.canSend(p, Caps.TYPE)` = „kann Brandts Reiter“ (`BrandtService.hasWindow`), sonst Chat-Menüs. |

| Fenster | Aktionen `a` |
|---|---|
| market | `refresh`, `close`, `rent` (plot, count, cash), `buy`, `cancel`, `collect`, `helper_add`/`helper_remove` (name), `shop_toggle` (Stand öffnen/schließen), `buy_counter` |
| shop | `refresh`, `close`, `buy` (id, count, cash), `offer_add` (amount, count; Ware aus der Hand), `offer_edit`, `offer_remove`, `toggle`, `collect` |
| buyer | `refresh`, `close`, `sell` (id = Item-ID, flag = alle) |
| board | `refresh`, `close`, `deliver` (id), `post` (count, amount, text, cash; Item aus der Hand), `cancel`, `pickup` |
| laden | `refresh`, `close`, `buy` (id, count, cash), `sell` (id, flag = alle); nur Brandts Lager (seit 0.7.0): `repair` (count = Inventarplatz, text = Kennung des Stapels aus der Ansicht, name = `konto`/`bar`/`marke`), `pickup`, `zeit_buy`, `pet_buy` (id = Art, text = Aussehen, name = Name, cash) |
| lottery | `refresh`, `close`, `buy` (count, cash), Wichteln: `give` (Stapel aus der Hand), `take`, `pickup` |
| advent | `refresh`, `close`, `open` (heutiges Türchen) |
| market, shop | zusätzlich `vote` |
| admin | `open`, `refresh`, `close`, `sel_expand`, `sel_clear`, `plot_create`, `plot_*`, `zone_create`, `zone_delete`, `buyer_add`/`_edit`/`_remove`, `jobs_reroll`, `job_remove`, `setting`, `reload`; seit 0.6.0 `advent_item`, `advent_clear`, `advent_coins` (value), `advent_text` (text), `advent_default` (count = Türchen, 0 = alle), `advent_reopen` (name, leer = alle) – Türchen in `count` |

Jede Ansicht trägt eine Sitzungsnummer (`View.session`); `close` schickt sie zurück und schließt nur genau diese
Sitzung. Absicherung: Block-Fenster gelten nur mit offener Sitzung am selben Block (≤ 8 Blöcke, Block noch da). Ein spätes
`close` eines alten Fensters beendet nur die Sitzung desselben Fenstertyps. Ansichten ohne Aktion höchstens alle
200 ms. Admin-Aktionen prüfen `Commands.LEVEL_GAMEMASTERS` bei jedem Paket. Fehlende Felder führen nicht zu
Ausnahmen; Ausnahmen in Aktionen werden geloggt und nicht weitergereicht.

## Bauschutz

| Event | Prüfung |
|---|---|
| `PlayerBlockBreakEvents.BEFORE` | Block im Stand → `canBuild` |
| `AttackBlockCallback` | Planer in der Hand → Ecke 1 setzen; sonst `canBuild` |
| `UseBlockCallback` | Markt-Blöcke frei; sonst geklickter Block und (mit Item in der Hand) der Zielblock; Theke nur im eigenen Stand |
| `UseItemCallback` | Eimer: angepeilter Block und Nachbar |
| `UseEntityCallback`, `AttackEntityCallback` | Nicht-Lebewesen und Rüstungsständer im Stand |

`canBuild`: kein Stand → ja; Admin → ja; Besitzer/Helfer eines vergebenen Stands → ja; freier Stand → nur wenn
`protectFree = false`. Nicht abgedeckt: Explosionen, Kolben und Flüssigkeiten von außen.

## Takt

| Alle | Was |
|---|---|
| 1 Tick | Musik |
| 10 Ticks | Umrisse (Planer, `/markt zeigen`), Hinweis beim Betreten (`Outlines`) |
| 20 Ticks | Event-Phasen, Öffnungszeiten, Ankündigungen, Bossbar, Atmos (`EventService`) |
| 100 Ticks | Tageswechsel, Ablauf und Warnungen (`StallAblauf`), neue Marktaufträge und Ablauf von Spieleraufträgen (`BoardService`), Ankauf-Abklingen, Lieferungen der Läden (`LadenService`), Fertigmeldungen der Werkstatt, Hologramme |
| 600 Ticks | Speichern, wenn sich etwas geändert hat (sofort, wenn ein Dienst `saveSoon` verlangt) |

Alles läuft im Server-Thread.

## Umstellung beim Start (seit 0.6.0)

Einstellungen haben `configVersion`, Weltdaten `version`. Ist eine Datei älter, läuft einmal die Umstellung
(`MarktConfig.migrate`, `MarktData.migrate`), vorher wird die Datei als `markt.json.vor-0.6.0` kopiert. Danach gleicht
`LagerService.sync` Brandts Lager mit `lager.items` ab (bei jedem Start und `/markt reload`).

## Brandts Fenster (seit 0.7.0)

Der Laden von Brandts Lager (`lager.laden`) bekommt in der Ansicht das Feld `brandt` (`Views.Brandt`: `werkstatt`,
`zeit`, `tierheim`; ein Feld `null` = Reiter aus) – nur für Clients, die `twogg_markt:caps` anmelden. `View.page`
wählt beim Öffnen den Reiter (`werkstatt`, `zeit`, `tierheim`; leer = Kaufen). `markt werkstatt|zeit|tierheim oeffnen`
öffnen damit das Fenster (`BrandtService.openWindow` → `LadenService.open(p, id, page)`); geht das nicht (alter Client, Lager
aus oder geschlossen), gilt der Chat-Weg wie in 0.6.1.

| Reiter | Daten | Aktion | Prüfung auf dem Server |
|---|---|---|---|
| Werkstatt | beschädigte Teile mit Platz, Kennung (Hash des Stapel-JSON), Abnutzung, verzaubert (ohne Flüche), Preis; Aufträge mit Restzeit; Marken | `repair`, `pickup` | Sitzung ≤ 8 Blöcke, „bei Brandt“, Platz enthält noch denselben Stapel (Kennung), reparierbar, Limit, Marke/Geld |
| Farmwelt-Zeit | `TimeShop.statusJson` unverändert (+ `available`) | `zeit_buy` → `TimeShop.buyJson` | macht die Farmwelt |
| Tierheim | Haustiere, Wochenstand, Sperrgrund, Arten mit Preis und Aussehen | `pet_buy` | Art angeboten, Aussehen bekannt, `Tierheim.nameProblem`, Wochen-/Tierlimit, „bei Brandt“, Preis aus der Config; 1 s Doppelklick-Schutz |

Antworten gehen in die Fußzeile (`View.message`/`error`), Erfolge zusätzlich in den Chat (`Reply.Window`).
