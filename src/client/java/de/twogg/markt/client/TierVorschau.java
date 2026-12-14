package de.twogg.markt.client;

import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.content.TierAussehen;
import de.twogg.markt.core.Tierheim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.Map;

/**
 * Vorschau im Tierheim (seit 0.7.0): das gewählte Tier mit seinem Aussehen als Modell, folgt der Maus wie die
 * Spielerfigur im Inventar. Nur Anzeige – das Tier existiert nur im Client und steht in keiner Welt. Klappt etwas nicht
 * (fehlende Variante, Fehler beim Zeichnen), bleibt der Kasten einfach leer.
 */
final class TierVorschau {
    private static boolean logged;

    private final Map<String, LivingEntity> cache = new HashMap<>();
    private ClientLevel level;

    /** Rahmen und Tier im Kasten {@code x..x+w, y..y+h}. */
    void render(GuiGraphicsExtractor g, String art, String variante, int x, int y, int w, int h, int mx, int my) {
        g.fill(x, y, x + w, y + h, 0xFF8590AA);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF5A647C);
        LivingEntity e = entity(art, variante);
        if (e == null) return;
        try {
            float bh = Math.max(0.3f, e.getBbHeight()), bw = Math.max(0.5f, e.getBbWidth());
            int scale = (int) Math.max(8, Math.min((h - 10) * 0.75f / bh, (w - 6) * 0.6f / bw));
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x + 1, y + 1, x + w - 1, y + h - 1, scale, 0.0625f, mx, my, e);
        } catch (RuntimeException | LinkageError ex) {
            fail(art + "/" + variante, ex);
            cache.put(art + "/" + variante, null);
        }
    }

    private LivingEntity entity(String art, String variante) {
        ClientLevel lv = Minecraft.getInstance().level;
        if (lv == null) return null;
        if (lv != level) {
            cache.clear();
            level = lv;
        }
        String key = art + "/" + variante;
        if (cache.containsKey(key)) return cache.get(key);
        LivingEntity e = null;
        try {
            e = create(lv, art, variante);
        } catch (RuntimeException | LinkageError ex) {
            fail(key, ex);
        }
        cache.put(key, e);
        return e;
    }

    private static LivingEntity create(ClientLevel lv, String artKey, String varKey) {
        Tierheim.Art a = Tierheim.Art.of(artKey);
        if (a == null) return null;
        Tierheim.Variante v = a.variante(varKey);
        if (v == null && !a.varianten.isEmpty()) v = a.varianten.getFirst();
        if (v == null) return null;
        Mob mob = TierAussehen.type(a).create(lv, EntitySpawnReason.LOAD);
        if (mob == null) return null;
        TierAussehen.apply(mob, lv, a, v);
        return mob;
    }

    private static void fail(String what, Throwable ex) {
        if (logged) return;
        logged = true;
        TwoggMarkt.LOGGER.warn("Tierheim-Vorschau für {} nicht möglich: {}", what, ex.toString());
    }
}
