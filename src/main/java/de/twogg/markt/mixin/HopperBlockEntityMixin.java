package de.twogg.markt.mixin;

import de.twogg.markt.server.Protection;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bauschutz an der Standgrenze (seit 0.7.1.s1): Trichter und Trichterloren außerhalb eines Stands saugen nicht aus
 * dessen Kisten (siehe {@link Protection#hopperBlocked}). Beide gehen über {@code HopperBlockEntity.suckInItems}.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
    @Inject(method = "suckInItems(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void markt$standKisten(Level level, Hopper hopper, CallbackInfoReturnable<Boolean> cir) {
        if (Protection.hopperBlocked(level, hopper)) cir.setReturnValue(false);
    }
}
