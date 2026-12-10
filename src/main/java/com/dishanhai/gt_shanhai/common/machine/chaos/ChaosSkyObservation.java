package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;

/** One authorized terminal subscription, never a global or per-frame native cache. */
final class ChaosSkyObservation {
    static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("gt_shanhai.chaos.seededSkyPreview", "true"));
    private static final boolean TRACE = Boolean.getBoolean("gt_shanhai.terminal.trace");
    private static final boolean NATIVE = Boolean.getBoolean("gt_shanhai.chaos.skySeedNative");
    private static final String CLOCKS = "gt_shanhai:chaos_sky_observed_v1";
    private static final int MAX_CLOCKS = 256;
    private static final long IDLE = Long.MIN_VALUE;
    private static final CompoundTag PENDING = mode(ChaosSkyPlan.MODE_PERSONAL), LEGACY = mode(ChaosSkyPlan.MODE_LEGACY);
    private String identity;
    private long epoch, requestedFirst = IDLE;
    private CompoundTag published = PENDING;
    private CompletableFuture<CompoundTag> pending;

    static CompoundTag mode(int mode) {
        var tag = new CompoundTag();
        tag.putInt("mode", mode);
        return tag;
    }

    CompoundTag snapshot(ServerPlayer player, long universe, long origin, long firstComputed) {
        if (!ENABLED) return LEGACY;
        var level = player.serverLevel();
        String dimension = level.dimension().location().toString();
        long viewerUniverse = ChaosSkyPlan.personalUniverse(universe, player.getUUID());
        String key = HexFormat.of().toHexDigits(ChaosSkyPlan.layoutSeed(viewerUniverse, origin, ChaosSkyPlan.fnv(dimension)));
        long tick = level.getGameTime();
        if (!key.equals(identity) || tick < epoch) {
            identity = key;
            var data = player.getPersistentData();
            var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
            epoch = observationEpoch(persisted, key, tick);
            data.put(Player.PERSISTED_NBT_TAG, persisted);
            requestedFirst = IDLE;
            published = PENDING;
            pending = null;
        }
        if (pending != null && pending.isDone()) {
            var result = pending.getNow(null);
            if (result != null) published = result;
            pending = null;
        }
        // A station that has already done real work can accelerate a new observer's timeline,
        // but never bypass that observer's initial, star-only interval.
        long first = firstComputed >= 0 && firstComputed <= tick ? Math.max(epoch, firstComputed) : -1;
        if (pending == null && requestedFirst != first) {
            requestedFirst = first;
            long start = epoch;
            Path nativeDirectory = net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get()
                    .resolve("cache/gt_shanhai/structures/native");
            pending = CompletableFuture.supplyAsync(() -> {
                long started = TRACE ? System.nanoTime() : 0;
                var plan = ChaosSkyPlan.create(nativeDirectory, viewerUniverse, origin, dimension, start, first, NATIVE);
                if (TRACE) GTDishanhaiMod.LOGGER.info("[CHAOS-PERSONAL-SKY] backend={} planNanos={} realCompute={}",
                        plan.nativeUsed() ? "rust" : "java", System.nanoTime() - started, first >= 0);
                var result = mode(ChaosSkyPlan.MODE_PERSONAL);
                result.putIntArray("plan", plan.encode());
                return result;
            }).exceptionally(error -> {
                GTDishanhaiMod.LOGGER.debug("Chaos sky plan unavailable", error);
                return null;
            });
        }
        return published;
    }

    static long observationEpoch(CompoundTag persisted, String hashedSite, long now) {
        var clocks = persisted.getCompound(CLOCKS);
        if (clocks.contains(hashedSite, Tag.TAG_LONG)) {
            long prior = clocks.getLong(hashedSite);
            if (prior >= 0 && prior <= now) return prior;
        }
        if (!clocks.contains(hashedSite) && clocks.size() >= MAX_CLOCKS) {
            clocks.getAllKeys().stream().min(Comparator.<String>comparingLong(clocks::getLong)
                    .thenComparing(Comparator.naturalOrder())).ifPresent(clocks::remove);
        }
        clocks.putLong(hashedSite, now);
        persisted.put(CLOCKS, clocks);
        return now;
    }
}
