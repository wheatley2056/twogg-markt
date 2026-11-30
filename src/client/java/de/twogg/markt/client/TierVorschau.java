package de.twogg.markt.client;

import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.core.Tierheim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;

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
        EntityType<? extends Mob> type = switch (a) {
            case KATZE -> EntityType.CAT;
            case HUND -> EntityType.WOLF;
            case PAPAGEI -> EntityType.PARROT;
            case FROSCH -> EntityType.FROG;
            case HASE -> EntityType.RABBIT;
            case AXOLOTL -> EntityType.AXOLOTL;
        };
        Mob mob = type.create(lv, EntitySpawnReason.LOAD);
        if (mob == null) return null;
        switch (a) {
            case KATZE -> mob.setComponent(DataComponents.CAT_VARIANT, holder(lv, Registries.CAT_VARIANT, v.mc()));
            case HUND -> mob.setComponent(DataComponents.WOLF_VARIANT, holder(lv, Registries.WOLF_VARIANT, v.mc()));
            case PAPAGEI -> mob.setComponent(DataComponents.PARROT_VARIANT, byName(Parrot.Variant.values(), v.mc()));
            case FROSCH -> mob.setComponent(DataComponents.FROG_VARIANT, holder(lv, Registries.FROG_VARIANT, v.mc()));
            case HASE -> mob.setComponent(DataComponents.RABBIT_VARIANT, byName(Rabbit.Variant.values(), v.mc()));
            case AXOLOTL -> mob.setComponent(DataComponents.AXOLOTL_VARIANT, byName(Axolotl.Variant.values(), v.mc()));
        }
        return mob;
    }

    private static <T> Holder<T> holder(ClientLevel lv, ResourceKey<Registry<T>> reg, String path) {
        return lv.registryAccess().lookupOrThrow(reg).get(ResourceKey.create(reg, Identifier.withDefaultNamespace(path)))
                .orElseThrow(() -> new IllegalStateException("Variante fehlt: " + reg.identifier() + " " + path));
    }

    private static <E extends Enum<E> & StringRepresentable> E byName(E[] values, String name) {
        for (E e : values) if (e.getSerializedName().equals(name)) return e;
        throw new IllegalStateException("Variante fehlt: " + name);
    }

    private static void fail(String what, Throwable ex) {
        if (logged) return;
        logged = true;
        TwoggMarkt.LOGGER.warn("Tierheim-Vorschau für {} nicht möglich: {}", what, ex.toString());
    }
}
