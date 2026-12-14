package de.twogg.markt.content;

import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link TierAussehen}: jede Tierart hat ihr Tier, und jede Variante mit festem Enum im Spiel (Papagei, Hase, Axolotl)
 * gibt es dort. Katze, Hund und Frosch kommen aus den Registries der Welt – das prüft der Tierheim-Client-Test.
 */
class TierAussehenTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void artZuTier() {
        assertEquals(EntityType.CAT, TierAussehen.type(Art.KATZE));
        assertEquals(EntityType.WOLF, TierAussehen.type(Art.HUND));
        assertEquals(EntityType.PARROT, TierAussehen.type(Art.PAPAGEI));
        assertEquals(EntityType.FROG, TierAussehen.type(Art.FROSCH));
        assertEquals(EntityType.RABBIT, TierAussehen.type(Art.HASE));
        assertEquals(EntityType.AXOLOTL, TierAussehen.type(Art.AXOLOTL));
        assertEquals(Art.values().length, Arrays.stream(Art.values()).map(TierAussehen::type).distinct().count());
    }

    @Test
    void enumVariantenGibtEsImSpiel() {
        for (Variante v : Art.PAPAGEI.varianten) assertEquals(v.mc(), TierAussehen.byName(Parrot.Variant.values(), v.mc()).getSerializedName());
        for (Variante v : Art.HASE.varianten) assertEquals(v.mc(), TierAussehen.byName(Rabbit.Variant.values(), v.mc()).getSerializedName());
        for (Variante v : Art.AXOLOTL.varianten) assertEquals(v.mc(), TierAussehen.byName(Axolotl.Variant.values(), v.mc()).getSerializedName());
        assertThrows(IllegalStateException.class, () -> TierAussehen.byName(Parrot.Variant.values(), "lila"));
    }
}
