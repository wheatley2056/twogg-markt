package de.twogg.markt.content;

import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.level.Level;

/** Tierart und Variante eines Tierheim-Tiers auf ein Minecraft-Tier übertragen – gemeinsam für Server und Vorschau. */
public final class TierAussehen {
    private TierAussehen() {}

    public static EntityType<? extends Mob> type(Art a) {
        return switch (a) {
            case KATZE -> EntityType.CAT;
            case HUND -> EntityType.WOLF;
            case PAPAGEI -> EntityType.PARROT;
            case FROSCH -> EntityType.FROG;
            case HASE -> EntityType.RABBIT;
            case AXOLOTL -> EntityType.AXOLOTL;
        };
    }

    /** Variante setzen; fehlt sie im Spiel: {@link IllegalStateException} („Variante fehlt: …“). */
    public static void apply(Mob mob, Level level, Art a, Variante v) {
        switch (a) {
            case KATZE -> mob.setComponent(DataComponents.CAT_VARIANT, holder(level, Registries.CAT_VARIANT, v.mc()));
            case HUND -> mob.setComponent(DataComponents.WOLF_VARIANT, holder(level, Registries.WOLF_VARIANT, v.mc()));
            case PAPAGEI -> mob.setComponent(DataComponents.PARROT_VARIANT, byName(Parrot.Variant.values(), v.mc()));
            case FROSCH -> mob.setComponent(DataComponents.FROG_VARIANT, holder(level, Registries.FROG_VARIANT, v.mc()));
            case HASE -> mob.setComponent(DataComponents.RABBIT_VARIANT, byName(Rabbit.Variant.values(), v.mc()));
            case AXOLOTL -> mob.setComponent(DataComponents.AXOLOTL_VARIANT, byName(Axolotl.Variant.values(), v.mc()));
        }
    }

    private static <T> Holder<T> holder(Level level, ResourceKey<Registry<T>> reg, String path) {
        return level.registryAccess().lookupOrThrow(reg).get(ResourceKey.create(reg, Identifier.withDefaultNamespace(path)))
                .orElseThrow(() -> new IllegalStateException("Variante fehlt: " + reg.identifier() + " " + path));
    }

    /** Enum-Variante nach ihrem Namen im Spiel; fehlt sie: {@link IllegalStateException}. */
    public static <E extends Enum<E> & StringRepresentable> E byName(E[] values, String name) {
        for (E e : values) if (e.getSerializedName().equals(name)) return e;
        throw new IllegalStateException("Variante fehlt: " + name);
    }
}
