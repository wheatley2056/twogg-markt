package de.twogg.markt.mixin;

import de.twogg.markt.server.TierheimService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Brandts Tierheim (seit 0.6.1.s2): Ein adoptierter Axolotl trägt Besitzer und Kennung als Entity-Tags. Vanilla nimmt
 * Tags nicht mit in den Eimer – darum schreibt der Markt sie beim Einfangen in die Eimer-Daten und hängt sie beim
 * Auskippen wieder an (sonst gälte er nach dem ersten Eimer als fremdes Tier und sein Tod würde nicht gestrichen).
 */
@Mixin(Axolotl.class)
public abstract class AxolotlBucketMixin {
    @Inject(method = "saveToBucketTag", at = @At("TAIL"))
    private void markt$saveHaustier(ItemStack bucket, CallbackInfo ci) {
        TierheimService.bucketSave((Axolotl) (Object) this, bucket);
    }

    @Inject(method = "loadFromBucketTag", at = @At("TAIL"))
    private void markt$loadHaustier(CompoundTag tag, CallbackInfo ci) {
        TierheimService.bucketLoad((Axolotl) (Object) this, tag);
    }
}
