package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.network.MillenniumHazardPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;
import java.util.WeakHashMap;

/** Only the authoritative world tick applies damage. No moving shell, halo or collection beam counts as a flare. */
public final class MillenniumHazard {
    public static final int WARNING_RADIUS = (int) MillenniumGeometry.CAGE_RADIUS;
    public static final int HEAT_RADIUS = 16;
    static final int CORE_DAMAGE = 16;
    static final int FLARE_DAMAGE = 32;
    private static final ResourceKey<DamageType> CORE = type("millennium_core");
    private static final ResourceKey<DamageType> LETHAL_CORE = type("millennium_core_lethal");
    private static final ResourceKey<DamageType> FLARE = type("millennium_flare");
    // Server thread only. Both hazards and all installations share the same interval for this player.
    private static final Map<ServerPlayer, Long> LAST_HIT = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_LETHAL_ATTEMPT = new WeakHashMap<>();

    private MillenniumHazard() {}

    private static ResourceKey<DamageType> type(String id) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(GTDishanhaiMod.MOD_ID, id));
    }

    public static boolean near(AABB player, Vec3 center) {
        return player.distanceToSqr(center) <= WARNING_RADIUS * WARNING_RADIUS;
    }

    static boolean ready(Long last, long tick) {
        return last == null || tick < last || tick - last >= 20;
    }

    private static boolean insideCore(AABB box, Vec3 center) {
        return box.distanceToSqr(center) < HEAT_RADIUS * HEAT_RADIUS;
    }

    static boolean lethal(MillenniumWork work, AABB box, Vec3 center) {
        return !work.shielded() && insideCore(box, center);
    }

    static int damage(MillenniumWork work, AABB local, MillenniumFlares flares) {
        if (work.shielded() || !near(local, Vec3.ZERO)) return 0;
        if (flares.touches(local)) return FLARE_DAMAGE;
        return insideCore(local, Vec3.ZERO) ? CORE_DAMAGE : 0;
    }

    static void tick(ServerLevel level, MillenniumWorld.Installation site, long tick) {
        if (site.work().shielded()) return;
        Vec3 center = site.center();
        MillenniumFlares flares = null;
        // Query the players themselves, including riders. A vehicle's contact is not its passenger's.
        for (var player : level.getPlayers(p -> p.isAlive() && !p.isSpectator() && near(p.getBoundingBox(), center))) {
            // A mode switch must not carry a survival cooldown into the lethal zone.
            // Creative players are still immune to flares outside the core.
            if (player.isCreative()) {
                if (lethal(site.work(), player.getBoundingBox(), center)
                        && ready(LAST_LETHAL_ATTEMPT.get(player), tick)) {
                    // Respect death cancellations from other mods without firing another event every tick.
                    LAST_LETHAL_ATTEMPT.put(player, tick);
                    var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(LETHAL_CORE);
                    player.hurt(new DamageSource(type), Float.MAX_VALUE);
                }
                continue;
            }
            if (!ready(LAST_HIT.get(player), tick)) continue;
            if (flares == null) {
                flares = new MillenniumFlares();
                flares.sample(Math.max(0, tick - site.startTick()));
            }
            int amount = damage(site.work(), player.getBoundingBox().move(-center.x, -center.y, -center.z), flares);
            if (amount == 0) continue;
            boolean flare = amount == FLARE_DAMAGE;
            var type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(flare ? FLARE : CORE);
            float before = player.getHealth();
            if (!player.hurt(new DamageSource(type), amount)) continue;
            LAST_HIT.put(player, tick);
            float loss = Math.max(0, before - player.getHealth());
            ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new MillenniumHazardPacket(level.dimension().location(), site.controller(), player.getId(), flare, loss));
        }
    }
}
