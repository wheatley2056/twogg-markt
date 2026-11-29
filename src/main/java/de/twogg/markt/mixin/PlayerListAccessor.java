package de.twogg.markt.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Spielerdaten sofort schreiben (seit 0.6.1.s1, Werkstatt): Nach Abgeben und Abholen werden Inventar und Werkstatt-Auftrag
 * gleich gespeichert – ein Absturz dazwischen kann ein Teil höchstens verdoppeln, nie verlieren.
 */
@Mixin(PlayerList.class)
public interface PlayerListAccessor {
    @Invoker("save")
    void markt$save(ServerPlayer player);
}
