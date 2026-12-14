package de.twogg.markt.client;

import de.twogg.kit.KitButton;
import de.twogg.kit.KitColors;
import de.twogg.kit.KitDraw;
import de.twogg.kit.KitIcon;
import de.twogg.kit.KitNav;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Werkstatt;
import de.twogg.markt.net.Screens;
import de.twogg.markt.net.Views;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Server-Laden (seit 0.4.0): Seite „Kaufen“ (feste Preise bzw. Waren mit Lager) und Seite „Verkaufen“ (Ankauf).
 * Geöffnet von einem NPC per {@code /markt laden oeffnen}. Brandts Lager hat seit 0.7.0 drei Reiter mehr: „Werkstatt“
 * (beschädigte Teile abgeben, fertige abholen), „Farmwelt-Zeit“ (Zusatzzeit der TwoGG Farmwelt) und „Tierheim“
 * (Haustier aussuchen, benennen, bezahlen). Der Server prüft alles; das Fenster zeigt nur an und schickt Wünsche.
 */
public class LadenScreen extends MarktScreen {
    static final String KAUFEN = "kaufen", VERKAUFEN = "verkaufen", WERKSTATT = "werkstatt", ZEIT = "zeit", TIERHEIM = "tierheim";

    private String tab;
    private String selected = "";
    private int times = 1;
    /** Zeitpunkt der letzten Ansicht (für Restzeiten, die im Fenster weiterlaufen). */
    private long received = System.currentTimeMillis();

    // Werkstatt
    private String repairCode = "";
    private int lastReady = -1;
    private int tickCount;

    // Tierheim
    private String art = "";
    private String variante = "";
    private String petName = "";
    private final List<KitButton> petBuy = new ArrayList<>();
    private final TierVorschau preview = new TierVorschau();
    /** Breite des Vorschau-Kastens rechts neben den Aussehen-Knöpfen. */
    private static final int PREVIEW_W = 54;

    LadenScreen(Views.View v) {
        super(null, v, v.title, v.subtitle, v.brandt != null ? 112 : 96);
        tab = v.offers.isEmpty() && !v.buyerItems.isEmpty() ? VERKAUFEN : KAUFEN;
        if (available(v.page)) tab = v.page;
        if (!v.offers.isEmpty()) selected = v.offers.getFirst().id;
        afterView();
    }

    @Override
    String screenId() {
        return Screens.LADEN;
    }

    @Override
    protected boolean sameContext(Views.View v) {
        return v.title.equals(view.title);
    }

    @Override
    protected void afterUpdate() {
        if (offer(selected) == null && !view.offers.isEmpty()) selected = view.offers.getFirst().id;
        if (view.page != null && !view.page.isEmpty() && available(view.page) && !view.page.equals(tab)) {
            tab = view.page;
            offset = 0;
        }
        if (!available(tab)) tab = KAUFEN;
        // Tier gekauft: Auswahl und Name zurücksetzen
        if (TIERHEIM.equals(tab) && !view.error && view.message != null && !view.message.isEmpty()) {
            petName = "";
            variante = "";
            art = "";
        }
        afterView();
    }

    private void afterView() {
        received = System.currentTimeMillis();
        Views.WerkstattInfo w = werkstatt();
        if (w != null && repair(repairCode) == null) repairCode = w.items.isEmpty() ? "" : w.items.getFirst().code;
        lastReady = readyCount();
        Views.TierheimInfo t = tierheim();
        if (t != null && artLine(art) == null) {
            art = "";
            variante = "";
        }
    }

    private boolean available(String t) {
        if (t == null) return false;
        return switch (t) {
            case KAUFEN, VERKAUFEN -> true;
            case WERKSTATT -> werkstatt() != null;
            case ZEIT -> view.brandt != null && view.brandt.zeit != null;
            case TIERHEIM -> tierheim() != null;
            default -> false;
        };
    }

    private Views.WerkstattInfo werkstatt() {
        return view.brandt == null ? null : view.brandt.werkstatt;
    }

    private Views.TierheimInfo tierheim() {
        return view.brandt == null ? null : view.brandt.tierheim;
    }

    private Views.OfferLine offer(String id) {
        for (Views.OfferLine o : view.offers) if (o.id.equals(id)) return o;
        return null;
    }

    private Views.RepairLine repair(String code) {
        Views.WerkstattInfo w = werkstatt();
        if (w == null) return null;
        for (Views.RepairLine l : w.items) if (l.code.equals(code)) return l;
        return null;
    }

    private Views.ArtLine artLine(String key) {
        Views.TierheimInfo t = tierheim();
        if (t == null) return null;
        for (Views.ArtLine a : t.arten) if (a.key.equals(key)) return a;
        return null;
    }

    private Views.VarLine varLine(Views.ArtLine a, String key) {
        if (a == null) return null;
        for (Views.VarLine v : a.varianten) if (v.key.equals(key)) return v;
        return null;
    }

    /** Restzeit eines Auftrags, im Fenster weitergezählt. */
    private long left(Views.OrderLine o) {
        return o.returned ? 0 : Math.max(0, o.remaining - (System.currentTimeMillis() - received));
    }

    private int readyCount() {
        Views.WerkstattInfo w = werkstatt();
        if (w == null) return 0;
        int n = 0;
        for (Views.OrderLine o : w.orders) if (left(o) <= 0) n++;
        return n;
    }

    private void pick(String t) {
        tab = t;
        offset = 0;
        armed = "";
        rebuildWidgets();
    }

    @Override
    protected int listRows() {
        return switch (tab) {
            case VERKAUFEN -> Math.max(1, (ch - 2 * PAD - 14) / ROW);
            case KAUFEN -> Math.max(1, (ch - 2 * PAD - 14 - 26) / ROW);
            case WERKSTATT -> repairRows();
            default -> 1;
        };
    }

    @Override
    protected int listTotal() {
        return switch (tab) {
            case VERKAUFEN -> view.buyerItems.size();
            case KAUFEN -> view.offers.size();
            case WERKSTATT -> werkstatt() == null ? 0 : werkstatt().items.size();
            default -> 0;
        };
    }

    @Override
    public void tick() {
        super.tick();
        // ein Auftrag ist inzwischen fertig: frische Ansicht holen (Knopf „Abholen“)
        if (werkstatt() != null && ++tickCount % 20 == 0) {
            int r = readyCount();
            if (r != lastReady) {
                lastReady = r;
                send("refresh");
            }
        }
    }

    @Override
    protected void build() {
        petBuy.clear();
        int i = 0;
        addNav(i++, new KitNav(0, 0, 0, KitIcon.BOX, "Kaufen", () -> String.valueOf(view.offers.size()), () -> KAUFEN.equals(tab), () -> pick(KAUFEN)));
        addNav(i++, new KitNav(0, 0, 0, KitIcon.ARROW_RIGHT, "Verkaufen", () -> String.valueOf(view.buyerItems.size()), () -> VERKAUFEN.equals(tab),
                () -> pick(VERKAUFEN)));
        if (werkstatt() != null) {
            addNav(i++, new KitNav(0, 0, 0, KitIcon.GEAR, "Werkstatt", () -> {
                Views.WerkstattInfo w = werkstatt();
                return w == null || w.orders.isEmpty() ? "" : String.valueOf(w.orders.size());
            }, () -> WERKSTATT.equals(tab), () -> pick(WERKSTATT)));
        }
        if (available(ZEIT)) {
            addNav(i++, new KitNav(0, 0, 0, KitIcon.RESTART, "Farmwelt-Zeit", () -> "", () -> ZEIT.equals(tab), () -> pick(ZEIT)));
        }
        if (tierheim() != null) {
            addNav(i++, new KitNav(0, 0, 0, KitIcon.EYE, "Tierheim", () -> "", () -> TIERHEIM.equals(tab), () -> pick(TIERHEIM)));
        }
        addFooterButton(KitButton.primary(0, 0, 70, "Fertig", b -> onClose()));
        switch (tab) {
            case VERKAUFEN -> buildSell();
            case WERKSTATT -> buildWerkstatt();
            case ZEIT -> buildZeit();
            case TIERHEIM -> buildTierheim();
            default -> buildBuy();
        }
    }

    // ------------------------------------------------------------------ Kaufen / Verkaufen

    private void buildSell() {
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int rows = listRows();
        pager(x + w, y - 2, listTotal(), rows);
        for (int i = 0; i < rows && offset + i < view.buyerItems.size(); i++) {
            Views.BuyerLine l = view.buyerItems.get(offset + i);
            int ry = y + 14 + i * ROW;
            boolean can = l.have > 0 && l.left != 0;
            addRenderableWidget(KitButton.second(x + w - 98, ry, 40, "1×", b -> sell(l.id, false))).active = can;
            addRenderableWidget(KitButton.primary(x + w - 54, ry, 54, "Alle", b -> sell(l.id, true)).accent(accent())).active = can;
        }
    }

    private void buildBuy() {
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int rows = listRows();
        pager(x + w, y - 2, listTotal(), rows);
        for (int i = 0; i < rows && offset + i < view.offers.size(); i++) {
            Views.OfferLine o = view.offers.get(offset + i);
            int ry = y + 14 + i * ROW;
            boolean sel = o.id.equals(selected);
            KitButton b = new KitButton(x, ry, w, 20, Component.empty(), null, sel ? KitButton.Style.PRIMARY : KitButton.Style.SECOND, bt -> {
                selected = o.id;
                times = 1;
                rebuildWidgets();
            });
            addRenderableWidget(b.accent(KitColors.darker(accent(), 0.35f)));
        }
        Views.OfferLine o = offer(selected);
        if (o == null) return;
        int by = cy + ch - PAD - 20;
        addRenderableWidget(KitButton.icon(x, by, 20, KitIcon.MINUS, "Weniger", b -> { times = Math.max(1, times - 1); rebuildWidgets(); }));
        addRenderableWidget(KitButton.icon(x + 60, by, 20, KitIcon.PLUS, "Mehr", b -> {
            times = Math.min(o.stock < 0 ? 64 : Math.max(1, Math.min(64, o.stock)), times + 1);
            rebuildWidgets();
        }));
        payToggle(x + 86, by, 60);
        int bw = Math.min(170, x + w - (x + 150));
        String label = (o.stock >= 0 && times > 1 ? "Kaufen · ab " : "Kaufen · ") + money(o.price * times);
        addRenderableWidget(KitButton.primary(x + w - bw, by, bw, KitDraw.fit(label, bw - 8), b -> {
            Views.Action a = Views.Action.of("buy");
            a.id = o.id;
            a.count = times;
            a.cash = cash;
            send(a);
        }).accent(accent())).active = o.stock != 0;
    }

    private void sell(String id, boolean all) {
        Views.Action a = Views.Action.of("sell");
        a.id = id;
        a.flag = all;
        send(a);
    }

    // ------------------------------------------------------------------ Werkstatt
    // Links die beschädigten Teile, rechts die Aufträge, unten die Knöpfe – passt auch ins kleine Fenster (GUI-Größe 3).

    private int splitX() {
        return cx + PAD + (cw - 2 * PAD) * 3 / 5;
    }

    /** Oberkante der Knopfzeile. */
    private int repairButtonsY() {
        return cy + ch - 12 - 22;
    }

    private int repairRows() {
        return Math.max(1, Math.min(6, (repairButtonsY() - 4 - (cy + PAD + 14)) / ROW));
    }

    private void buildWerkstatt() {
        Views.WerkstattInfo wi = werkstatt();
        if (wi == null) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int lw = splitX() - x - 6;
        int rows = repairRows();
        pager(x + lw, y - 2, wi.items.size(), rows);
        for (int i = 0; i < rows && offset + i < wi.items.size(); i++) {
            Views.RepairLine l = wi.items.get(offset + i);
            int ry = y + 14 + i * ROW;
            boolean sel = l.code.equals(repairCode);
            RowButton b = new RowButton(x, ry, lw, sel, stack(l.item).getHoverName().getString(), bt -> {
                repairCode = l.code;
                rebuildWidgets();
            });
            addRenderableWidget(b.accent(KitColors.darker(accent(), 0.35f)));
        }
        Views.RepairLine sel = repair(repairCode);
        boolean room = wi.orders.size() < Math.max(1, wi.maxOrders);
        int by = repairButtonsY();
        int bx = x;
        KitButton konto = addRenderableWidget(KitButton.primary(bx, by, 96, KitDraw.fit("Konto · " + (sel == null ? "–" : money(sel.fee)), 90),
                b -> submitRepair("konto")).accent(accent()));
        konto.active = sel != null && room;
        bx += 100;
        if (view.allowCash) {
            addRenderableWidget(KitButton.second(bx, by, 48, "Bar", b -> submitRepair("bar"))).active = sel != null && room;
            bx += 52;
        }
        if (wi.tokensOn && wi.tokens > 0) {
            addRenderableWidget(KitButton.second(bx, by, 120, "Werkstattmarke (" + wi.tokens + ")", b -> submitRepair("marke"))).active = sel != null && room;
        }
        if (readyCount() > 0) {
            addRenderableWidget(KitButton.primary(x + w - 64, by, 64, "Abholen", b -> send("pickup")).accent(accent()));
        }
    }

    private void submitRepair(String mode) {
        Views.RepairLine l = repair(repairCode);
        if (l == null) return;
        Views.Action a = Views.Action.of("repair");
        a.count = l.slot;
        a.text = l.code;
        a.name = mode;
        a.cash = "bar".equals(mode);
        send(a);
    }

    private void renderWerkstatt(GuiGraphicsExtractor g) {
        Views.WerkstattInfo wi = werkstatt();
        if (wi == null) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int sx = splitX();
        KitDraw.label(g, "Beschädigt", x, y);
        if (wi.items.isEmpty()) {
            KitDraw.wrapped(g, Component.literal("Nichts zu reparieren – beschädigte Werkzeuge, Waffen und Rüstung im Inventar erscheinen hier."),
                    x, y + 16, sx - x - 8, KitColors.TEXT_SOFT);
        }
        KitDraw.label(g, "Aufträge " + wi.orders.size() + "/" + wi.maxOrders, sx, y);
        if (wi.orders.isEmpty()) KitDraw.wrapped(g, Component.literal("Keine – Brandt hat gerade nichts von dir."), sx, y + 16, x + w - sx, KitColors.FAINT);
        String hint = "Fertig nach " + Werkstatt.remainingText(wi.minutes * 60_000L).replace("60 Min", "1 Stunde") + " · höchstens " + wi.maxOrders
                + " Aufträge · Verzauberungen bleiben" + (wi.tokensOn ? " · Marken: " + wi.tokens : "");
        text(g, KitDraw.fit(hint, w), x, cy + ch - 10, KitColors.FAINT);
    }

    private void overlayWerkstatt(GuiGraphicsExtractor g) {
        Views.WerkstattInfo wi = werkstatt();
        if (wi == null) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int sx = splitX();
        int lw = sx - x - 6;
        int rows = repairRows();
        for (int i = 0; i < rows && offset + i < wi.items.size(); i++) {
            Views.RepairLine l = wi.items.get(offset + i);
            int ry = y + 14 + i * ROW;
            ItemStack s = stack(l.item);
            if (!s.isEmpty()) g.item(s, x + 3, ry + 2);
            String price = money(l.fee);
            int tw = lw - 32 - font.width(price);
            text(g, KitDraw.fit(s.getHoverName().getString(), tw), x + 24, ry + 1, KitColors.TEXT);
            text(g, KitDraw.fit(l.wear + " %" + (l.enchanted ? " · verzaubert" : ""), tw), x + 24, ry + 11, KitColors.MUTED);
            right(g, price, x + lw - 6, ry + 6, KitColors.TEXT);
        }
        int rw = x + w - sx;
        for (int i = 0; i < wi.orders.size() && y + 14 + (i + 1) * ROW <= repairButtonsY(); i++) {
            Views.OrderLine o = wi.orders.get(i);
            int ry = y + 14 + i * ROW;
            ItemStack s = stack(o.item);
            if (!s.isEmpty()) g.item(s, sx, ry + 2);
            long left = left(o);
            String state = o.returned ? "zurück – abholbereit" : left <= 0 ? "fertig – abholen" : "noch " + Werkstatt.remainingText(left);
            String pay = o.marke ? " · Marke" : o.fee > 0 ? " · " + money(o.fee) : "";
            text(g, KitDraw.fit(s.isEmpty() ? o.itemId : s.getHoverName().getString(), rw - 20), sx + 20, ry + 1, KitColors.TEXT);
            text(g, KitDraw.fit(state + pay, rw - 20), sx + 20, ry + 11, left <= 0 ? KitColors.GREEN_TEXT : KitColors.MUTED);
        }
    }

    // ------------------------------------------------------------------ Farmwelt-Zeit

    private void buildZeit() {
        Views.ZeitInfo z = view.brandt == null ? null : view.brandt.zeit;
        if (z == null || !z.available || !z.enabled) return;
        int x = cx + PAD, w = cw - 2 * PAD;
        int by = cy + ch - PAD - 20;
        String label = "Kaufen · " + (z.priceText == null || z.priceText.isEmpty() ? num(z.price) : z.priceText);
        addRenderableWidget(KitButton.primary(x + w - 170, by, 170, KitDraw.fit(label, 162), b -> send("zeit_buy")).accent(accent())).active = z.canBuy;
    }

    private void renderZeit(GuiGraphicsExtractor g) {
        Views.ZeitInfo z = view.brandt == null ? null : view.brandt.zeit;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        KitDraw.label(g, "Mehr Zeit in der Farmwelt", x, y);
        if (z == null || !z.available) {
            text(g, "Farmwelt nicht verfügbar.", x, y + 16, KitColors.AMBER_TEXT);
            KitDraw.wrapped(g, Component.literal("Brandt kann dir gerade keine Zusatzzeit verkaufen – die Farmwelt ist auf diesem Server nicht erreichbar."),
                    x, y + 30, w, KitColors.TEXT_SOFT);
            return;
        }
        if (!z.enabled) {
            text(g, "Der Zeitkauf ist gerade abgeschaltet.", x, y + 16, KitColors.AMBER_TEXT);
            if (z.reason != null && !z.reason.isEmpty()) KitDraw.wrapped(g, Component.literal(z.reason), x, y + 30, w, KitColors.TEXT_SOFT);
            return;
        }
        int ly = y + 16;
        String price = z.priceText == null || z.priceText.isEmpty() ? num(z.price) : z.priceText;
        text(g, "+" + z.minutes + " Min Farmwelt-Zeit für " + price, x, ly, KitColors.TEXT);
        ly += 13;
        text(g, KitDraw.fit("Einmal pro Woche · gilt heute bis 05:00 Uhr"
                + (z.dayEndsInSeconds > 0 ? " (noch " + Werkstatt.remainingText(z.dayEndsInSeconds * 1000L) + ")" : ""), w), x, ly, KitColors.MUTED);
        ly += 13;
        if (z.remainingSeconds != null) {
            text(g, "Heute noch übrig: " + (z.remainingSeconds <= 0 ? "nichts" : Werkstatt.remainingText(z.remainingSeconds * 1000L)), x, ly, KitColors.TEXT_SOFT);
            ly += 13;
        }
        ly += 4;
        if (z.reason != null && !z.reason.isEmpty()) ly += KitDraw.wrapped(g, Component.literal(z.reason), x, ly, w, KitColors.AMBER_TEXT) + 4;
        if (z.warning != null && !z.warning.isEmpty()) KitDraw.wrapped(g, Component.literal(z.warning), x, ly, w, KitColors.AMBER_TEXT);
    }

    // ------------------------------------------------------------------ Tierheim
    // Schritt 1: Tierart (Kacheln). Schritt 2: Aussehen, Name, bezahlen – passt auch ins kleine Fenster.

    private void buildTierheim() {
        Views.TierheimInfo t = tierheim();
        if (t == null) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        boolean blocked = !t.blocker.isEmpty();
        Views.ArtLine a = artLine(art);
        int gap = 4;
        if (a == null || blocked) {
            int cols = 3, tw = (w - (cols - 1) * gap) / cols;
            for (int i = 0; i < t.arten.size(); i++) {
                Views.ArtLine al = t.arten.get(i);
                int bx = x + (i % cols) * (tw + gap), by = tilesY(t) + (i / cols) * 22;
                KitButton b = KitButton.second(bx, by, tw, KitDraw.fit(al.label + " · " + money(al.price), tw - 6), bt -> {
                    art = al.key;
                    variante = "";
                    rebuildWidgets();
                });
                addRenderableWidget(b).active = !blocked;
            }
            return;
        }
        addRenderableWidget(new KitButton(x + w - 90, y - 2, 90, 14, Component.literal("Andere Tierart"), KitIcon.ARROW_LEFT, KitButton.Style.SECOND, b -> {
            art = "";
            variante = "";
            rebuildWidgets();
        }));
        int gw = w - PREVIEW_W - 6;
        int vcols = gw >= 420 ? 4 : 3, vw = (gw - (vcols - 1) * gap) / vcols;
        for (int i = 0; i < a.varianten.size(); i++) {
            Views.VarLine v = a.varianten.get(i);
            int bx = x + (i % vcols) * (vw + gap), by = y + 30 + (i / vcols) * 18;
            boolean sel = v.key.equals(variante);
            addRenderableWidget(new KitButton(bx, by, vw, 16, Component.literal(KitDraw.fit(v.label, vw - 4)), null,
                    sel ? KitButton.Style.PRIMARY : KitButton.Style.SECOND, bt -> {
                variante = v.key;
                rebuildWidgets();
            }).accent(accent()));
        }
        int ny = cy + ch - 20 - 12;
        input(x, ny, 140, "Name", petName, Tierheim.MAX_NAME, s -> {
            petName = s;
            updatePetButtons();
        });
        int bx = x + 146;
        petBuy.add(addRenderableWidget(KitButton.primary(bx, ny, 100, KitDraw.fit("Konto · " + money(a.price), 94), b -> buyPet(false)).accent(accent())));
        if (view.allowCash) petBuy.add(addRenderableWidget(KitButton.second(bx + 104, ny, 48, "Bar", b -> buyPet(true))));
        updatePetButtons();
    }

    private static String weekText(Views.TierheimInfo t) {
        if (!t.blocker.isEmpty()) return t.blocker;
        if (t.left > 0) return "Diese Woche: noch " + t.left + (t.left == 1 ? " Adoption" : " Adoptionen") + " frei · neue Woche ab " + t.next;
        return "Diese Woche schon adoptiert – nächste Adoption ab " + t.next + ".";
    }

    /** Oberkante der Tier-Kacheln (unter dem Wochenstand, der umbrechen kann). */
    private int tilesY(Views.TierheimInfo t) {
        int lines = Math.max(1, font.split(Component.literal(weekText(t)), cw - 2 * PAD).size());
        return cy + PAD + 12 + lines * 10 + 18;
    }

    private void updatePetButtons() {
        boolean ok = varLine(artLine(art), variante) != null && Tierheim.nameProblem(petName) == null;
        for (KitButton b : petBuy) b.active = ok;
    }

    private void buyPet(boolean bar) {
        Views.Action act = Views.Action.of("pet_buy");
        act.id = art;
        act.text = variante;
        act.name = Tierheim.cleanName(petName);
        act.cash = bar;
        send(act);
    }

    private void renderTierheim(GuiGraphicsExtractor g, int mx, int my) {
        Views.TierheimInfo t = tierheim();
        if (t == null) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        Views.ArtLine a = artLine(art);
        if (a == null || !t.blocker.isEmpty()) {
            String pets = "Deine Haustiere: " + t.pets + "/" + t.maxPets + (t.petNames.isEmpty() ? "" : " · " + String.join(", ", t.petNames));
            text(g, KitDraw.fit(pets, w), x, y, KitColors.TEXT);
            String week = weekText(t);
            int color = !t.blocker.isEmpty() ? KitColors.AMBER_TEXT : t.left > 0 ? KitColors.GREEN_TEXT : KitColors.MUTED;
            KitDraw.wrapped(g, Component.literal(week), x, y + 12, w, color);
            int top = tilesY(t);
            KitDraw.label(g, "Tier aussuchen", x, top - 12);
            int rows = (t.arten.size() + 2) / 3;
            if (t.blocker.isEmpty()) {
                KitDraw.wrapped(g, Component.literal("Tier wählen, dann Aussehen und Namen. Katze, Hund und Papagei sind gezähmt, Frosch und Hase kommen "
                        + "an der Leine, der Axolotl im Eimer."), x, top + rows * 22 + 4, w, KitColors.FAINT);
            }
            return;
        }
        text(g, KitDraw.fit((a.female ? "Eine " : "Ein ") + a.label + " · " + money(a.price) + " · " + a.hint, w - 96), x, y + 1, KitColors.TEXT);
        KitDraw.label(g, (a.look.equals("Farbe") ? "Welche " : "Welches ") + a.look + "?", x, y + 17);
        int ny = cy + ch - 20 - 12;
        preview.render(g, a.key, variante, x + w - PREVIEW_W, y + 16, PREVIEW_W, ny - 4 - (y + 16), mx, my);
        Views.VarLine v = varLine(a, variante);
        String info;
        int c = KitColors.FAINT;
        if (v == null) info = "Erst das Aussehen wählen.";
        else if (petName.isBlank()) info = (a.female ? "Wie soll sie heißen?" : "Wie soll er heißen?") + " Höchstens " + Tierheim.MAX_NAME + " Zeichen.";
        else {
            String problem = Tierheim.nameProblem(petName);
            if (problem != null) {
                info = problem;
                c = KitColors.AMBER_TEXT;
            } else {
                info = (a.female ? "Eine " : "Ein ") + a.label + ", " + v.label + ", namens „" + Tierheim.cleanName(petName) + "“ – " + money(a.price) + ".";
                c = KitColors.TEXT_SOFT;
            }
        }
        text(g, KitDraw.fit(info, w), x, ny + 23, c);
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected void renderContent(GuiGraphicsExtractor g, int mx, int my, float d) {
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        switch (tab) {
            case VERKAUFEN -> {
                KitDraw.label(g, "Ankauf · Auszahlung " + (view.payCash ? "bar" : "aufs Konto"), x, y);
                if (view.buyerItems.isEmpty()) KitDraw.wrapped(g, Component.literal("Hier wird nichts angekauft."), x, y + 16, w, KitColors.TEXT_SOFT);
                int rows = listRows();
                for (int i = 0; i < rows && offset + i < view.buyerItems.size(); i++) {
                    Views.BuyerLine l = view.buyerItems.get(offset + i);
                    int ry = y + 14 + i * ROW;
                    if (i % 2 == 0) g.fill(x, ry, x + w - 102, ry + 20, 0x18FFFFFF);
                    item(g, l.item, x + 2, ry + 2);
                    String price = l.bundle + " Stück → " + money(l.price);
                    int right = x + w - 106;
                    text(g, KitDraw.fit(l.name, right - (x + 22) - font.width(price) - 8), x + 22, ry + 1, KitColors.TEXT);
                    String info = "dabei " + l.have + (!l.note.isEmpty() ? " · " + l.note : l.left >= 0 ? " · heute noch " + l.left : "");
                    text(g, KitDraw.fit(info, right - (x + 22) - font.width(price) - 8), x + 22, ry + 11, l.have > 0 ? KitColors.MUTED : KitColors.FAINT);
                    right(g, price, right, ry + 6, KitColors.TEXT);
                }
            }
            case WERKSTATT -> renderWerkstatt(g);
            case ZEIT -> renderZeit(g);
            case TIERHEIM -> renderTierheim(g, mx, my);
            default -> {
                KitDraw.label(g, "Angebot", x, y);
                if (view.offers.isEmpty()) KitDraw.wrapped(g, Component.literal("Hier gibt es gerade nichts zu kaufen."), x, y + 16, w, KitColors.TEXT_SOFT);
                Views.OfferLine o = offer(selected);
                if (o != null) {
                    int by = cy + ch - PAD - 20;
                    String n = times + "×";
                    g.text(font, n, x + 40 - font.width(n) / 2, by + 6, KitColors.TEXT, false);
                }
            }
        }
        footer(g);
    }

    @Override
    protected void renderOverlay(GuiGraphicsExtractor g, int mx, int my, float d) {
        if (WERKSTATT.equals(tab)) {
            overlayWerkstatt(g);
            return;
        }
        if (!KAUFEN.equals(tab)) return;
        int x = cx + PAD, y = cy + PAD, w = cw - 2 * PAD;
        int rows = listRows();
        for (int i = 0; i < rows && offset + i < view.offers.size(); i++) {
            Views.OfferLine o = view.offers.get(offset + i);
            int ry = y + 14 + i * ROW;
            item(g, o.item, x + 3, ry + 2);
            String price = o.count + "× für " + money(o.price);
            if (o.note.isEmpty()) {
                text(g, KitDraw.fit(o.name, w - 40 - font.width(price)), x + 24, ry + 6, KitColors.TEXT);
            } else {
                text(g, KitDraw.fit(o.name, w - 40 - font.width(price)), x + 24, ry + 1, KitColors.TEXT);
                text(g, KitDraw.fit(o.note, w - 40 - font.width(price)), x + 24, ry + 11, o.stock <= 0 ? KitColors.AMBER_TEXT : KitColors.MUTED);
            }
            right(g, price, x + w - 8, ry + 6, o.stock == 0 ? KitColors.AMBER_TEXT : KitColors.TEXT);
        }
    }

    /**
     * Listenzeile als Knopf: Der Text (Itemname) steht nur in der Beschriftung für Sprachausgabe und Tests; gezeichnet
     * werden Icon, Name und Preis darüber ({@link #renderOverlay}).
     */
    static final class RowButton extends KitButton {
        RowButton(int x, int y, int w, boolean selected, String label, Consumer<KitButton> onPress) {
            super(x, y, w, 20, Component.literal(label), null, selected ? Style.PRIMARY : Style.SECOND, onPress);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            Component m = getMessage();
            setMessage(Component.empty());
            super.extractContents(g, mouseX, mouseY, partial);
            setMessage(m);
        }
    }
}
