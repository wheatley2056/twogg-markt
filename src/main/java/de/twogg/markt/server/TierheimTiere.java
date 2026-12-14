package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.TwoggMarkt;
import de.twogg.markt.content.TierAussehen;
import de.twogg.markt.core.Tierheim;
import de.twogg.markt.core.Tierheim.Art;
import de.twogg.markt.core.Tierheim.Variante;
import de.twogg.markt.core.Uuids;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import static de.twogg.markt.server.TierheimService.cfg;

/** Haustiere aus dem Tierheim in der Welt: erzeugen, Platz suchen, Eimer (Axolotl), Schutz vor Fremden, Tod. */
public final class TierheimTiere {
    private TierheimTiere() {}

    /** Tier fertig machen (noch nicht in der Welt) und auf einen freien Platz neben dem Spieler stellen; kein Platz: {@code null}. */
    static Mob create(ServerLevel level, ServerPlayer p, Art a, Variante v, String name, String id) {
        Mob mob = TierAussehen.type(a).create(level, EntitySpawnReason.COMMAND);
        if (mob == null) return null;
        BlockPos spot = spot(level, p, mob);
        if (spot == null) return null;
        mob.snapTo(spot.getBottomCenter(), p.getYRot() + 180f, 0f);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.COMMAND, null);
        if (mob instanceof AgeableMob am) am.setAge(0);   // kein Jungtier
        TierAussehen.apply(mob, level, a, v);
        mob.setCustomName(Component.literal(name));
        mob.setPersistenceRequired();
        mob.addTag(Tierheim.OWNER_TAG + p.getUUID());
        mob.addTag(Tierheim.PET_TAG + id);
        if (mob instanceof TamableAnimal t) {
            t.tame(p);
            t.setOrderedToSit(false);
            t.setInSittingPose(false);
        }
        mob.setHealth(mob.getMaxHealth());
        return mob;
    }

    /**
     * Freier Boden neben dem Spieler: fester Block darunter, Platz für das Tier, kein Wasser/keine Lava, kein Feuer o. Ä.
     * Bevorzugt vor dem Spieler (er sieht das Tier gleich), höchstens 3 Blöcke weit und 2 hoch/tief.
     */
    static BlockPos spot(ServerLevel level, ServerPlayer p, Mob mob) {
        BlockPos base = p.blockPosition();
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 front = p.position().add(look.x * 1.6, 0, look.z * 1.6);
        List<BlockPos> cands = new ArrayList<>();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = -2; dy <= 2; dy++) cands.add(base.offset(dx, dy, dz));
            }
        }
        cands.sort(Comparator.comparingDouble((BlockPos b) -> Math.abs(b.getY() - base.getY()) * 2.0 + b.getBottomCenter().distanceTo(front)));
        for (BlockPos pos : cands) {
            if (!level.getWorldBorder().isWithinBounds(pos)) continue;
            BlockPos below = pos.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
            mob.snapTo(pos.getBottomCenter(), 0f, 0f);
            if (!level.noCollision(mob, mob.getBoundingBox()) || level.containsAnyLiquid(mob.getBoundingBox())) continue;
            if (mob.getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(mob, pos)) < 0) continue;
            return pos;
        }
        return null;
    }

    /** Axolotl-Eimer mit Name, Aussehen und Besitzer (in den Eimer-Daten, übersteht das Auskippen). */
    static ItemStack bucket(ServerPlayer p, Variante v, String name, String id) {
        ItemStack s = new ItemStack(Items.AXOLOTL_BUCKET);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.AXOLOTL_VARIANT, TierAussehen.byName(Axolotl.Variant.values(), v.mc()));
        s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Axolotl, " + v.label() + " – aus " + cfg().npc + "s Tierheim")
                .withStyle(s2 -> s2.withItalic(false).withColor(ChatFormatting.GRAY)))));
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, s, tag -> {
            tag.putInt("Age", 0);
            CompoundTag own = new CompoundTag();
            own.putString("owner", p.getUUID().toString());
            own.putString("id", id);
            tag.put(Tierheim.BUCKET_KEY, own);
        });
        return s;
    }

    /** Mixin {@code AxolotlBucketMixin}: beim Einfangen Besitzer und Kennung in den Eimer schreiben. */
    public static void bucketSave(Mob mob, ItemStack bucket) {
        String owner = Tierheim.ownerFromTags(mob.entityTags());
        String id = Tierheim.petFromTags(mob.entityTags());
        if (owner == null || id == null) return;
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            CompoundTag own = new CompoundTag();
            own.putString("owner", owner);
            own.putString("id", id);
            tag.put(Tierheim.BUCKET_KEY, own);
        });
    }

    /** Mixin {@code AxolotlBucketMixin}: beim Auskippen Besitzer und Kennung wieder ans Tier hängen. */
    public static void bucketLoad(Mob mob, CompoundTag tag) {
        CompoundTag own = tag.getCompound(Tierheim.BUCKET_KEY).orElse(null);
        if (own == null) return;
        String owner = own.getStringOr("owner", "");
        String id = own.getStringOr("id", "");
        if (owner.isEmpty() || id.isEmpty()) return;
        mob.addTag(Tierheim.OWNER_TAG + owner);
        mob.addTag(Tierheim.PET_TAG + id);
        mob.setPersistenceRequired();
        if (!MarktRuntime.running()) return;
        Tierheim.Halter h = MarktRuntime.data().tierheim.get(owner);
        Tierheim.Tier t = h == null ? null : h.tier(id);
        if (t != null) {
            t.entity = mob.getUUID().toString();
            MarktRuntime.markDirty();
        }
    }

    /** Besitzer eines Haustiers aus dem Tierheim, sonst {@code null}. Zähmbare: eingetragener Besitzer, sonst der Tag. */
    public static UUID owner(Entity e) {
        String tag = Tierheim.ownerFromTags(e.entityTags());
        if (tag == null) return null;
        if (e instanceof TamableAnimal t && t.getOwnerReference() != null) return t.getOwnerReference().getUUID();
        return Uuids.parse(tag);
    }

    /** Darf der Spieler das Tier anfassen (schlagen, anleinen, reiten, benutzen)? Besitzer und Admins ja, Fremde nein. */
    public static boolean mayTouch(Player player, Entity e) {
        UUID owner = owner(e);
        if (owner == null || owner.equals(player.getUUID())) return true;
        return player instanceof ServerPlayer sp && AdminService.isAdmin(sp);
    }

    public static void register() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> guard(player, entity));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> guard(player, entity));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getEntity() instanceof Player pl) || mayTouch(pl, entity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> died(entity));
    }

    static InteractionResult guard(Player player, Entity entity) {
        if (!(player instanceof ServerPlayer sp) || mayTouch(sp, entity)) return InteractionResult.PASS;
        long now = System.currentTimeMillis();
        Long last = TierheimService.LAST_HINT.get(sp.getUUID());
        if (last == null || now - last > 1500) {
            TierheimService.LAST_HINT.put(sp.getUUID(), now);
            String owner = ownerName(owner(entity));
            sp.sendOverlayMessage(Component.literal((entity.hasCustomName() ? entity.getCustomName().getString() : "Das Tier") + " gehört "
                    + (owner == null ? "jemand anderem" : owner) + ".").withStyle(ChatFormatting.RED));
        }
        sp.containerMenu.sendAllDataToRemote();
        return InteractionResult.FAIL;
    }

    static String ownerName(UUID id) {
        if (id == null || !MarktRuntime.running()) return null;
        Tierheim.Halter h = TierheimService.find(id);
        return h == null || h.name.isBlank() ? null : h.name;
    }

    /** Tod: aus der Liste streichen (zählt nicht mehr zum Limit). */
    static void died(LivingEntity e) {
        if (!MarktRuntime.running()) return;
        String owner = Tierheim.ownerFromTags(e.entityTags());
        String id = Tierheim.petFromTags(e.entityTags());
        if (owner == null || id == null) return;
        Tierheim.Halter h = MarktRuntime.data().tierheim.get(owner);
        Tierheim.Tier t = h == null ? null : h.tier(id);
        if (t == null) return;
        h.tiere.remove(t);
        MarktRuntime.saveSoon();
        TwoggMarkt.LOGGER.info("Tierheim: {} von {} ist gestorben ({}), noch {} Haustiere", t.name, h.name, id, h.tiere.size());
        var server = MarktRuntime.server();
        UUID ownerId = Uuids.parse(owner);
        ServerPlayer p = ownerId == null ? null : server.getPlayerList().getPlayer(ownerId);
        if (p != null) {
            p.sendSystemMessage(Component.literal("Dein Haustier " + t.name + " ist gestorben. Du hast jetzt " + h.tiere.size() + "/" + cfg().maxPets
                    + " Haustiere.").withStyle(ChatFormatting.GRAY));
        }
    }
}
