package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 客户端的降水和余水。使用世界刻而非旋转相位，暂停、转子复位均不会改变水量。 */
final class MillenniumRain {
    record Cycle(Vector4f shell, Vector4f ring, Vector4f inner) {}
    enum Exposure { UNLOADED, DRY, RAIN }

    private final Map<BlockPos, Film> films = new HashMap<>();
    private List<MillenniumWorld.Installation> previous;
    private long lastTick = Long.MIN_VALUE;

    void reset() {
        if (previous == null) return;
        films.clear();
        previous = null;
        lastTick = Long.MIN_VALUE;
    }

    void update(ClientLevel level, List<MillenniumWorld.Installation> sites, Vec3 eye) {
        long tick = level.getGameTime();
        if (tick == lastTick && sites == previous) return;
        float rain = level.dimensionType().hasSkyLight() ? level.getRainLevel(1f) : 0f;
        update(sites, eye, tick, rain, pos -> exposure(level, pos));
    }

    void update(List<MillenniumWorld.Installation> sites, Vec3 eye, long tick, float rain,
                Function<BlockPos, Exposure> probe) {
        if (sites.isEmpty()) {
            reset();
            return;
        }
        // A server time packet can move the client back a few ticks. Keep the existing film
        // and let the clock catch up without applying those ticks twice. Level changes reset separately.
        if (tick < lastTick) {
            if (lastTick - tick > 20) reset();
            else tick = lastTick;
        }
        previous = sites;
        lastTick = tick;
        for (var film : films.values()) film.keep = false;
        for (var site : sites) {
            if (tick < site.startTick()) continue;
            var film = films.get(site.controller());
            if (site.center().distanceToSqr(eye) > 512 * 512) {
                if (film != null) film.keep = true;
                continue;
            }
            if (film == null) {
                if (rain <= 0) continue;
                film = new Film();
                films.put(site.controller(), film);
            }
            film.advance(site, eye, tick, rain, probe);
        }
        films.values().removeIf(f -> !f.keep);
    }

    private static Exposure exposure(ClientLevel level, BlockPos pos) {
        // ClientLevel.hasChunk always returns true in 1.20.1. Do not use its empty chunk fallback.
        int x = pos.getX(), z = pos.getZ();
        var chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return Exposure.UNLOADED;
        if (chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) >= pos.getY()) return Exposure.DRY;
        return level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN
                ? Exposure.RAIN : Exposure.DRY;
    }

    Cycle cycle(MillenniumWorld.Installation site, double time, boolean reduced) {
        var f = films.get(site.controller());
        if (f == null) return null;
        float seconds = reduced ? 0 : (float) ((time % 2400) / 20);
        return new Cycle(new Vector4f(f.outer.rain, f.outer.water, seconds, f.cage.rain),
                new Vector4f(f.belt.rain, f.belt.water, f.latitude.rain, f.latitude.water),
                new Vector4f(f.middle.rain, f.middle.water, f.inner.rain, f.inner.water));
    }

    private static final class Film {
        private final Band outer = new Band(), middle = new Band(), inner = new Band();
        private final Band belt = new Band(), latitude = new Band(), cage = new Band();
        private long tick = Long.MIN_VALUE;
        private boolean keep;

        void advance(MillenniumWorld.Installation site, Vec3 eye, long now, float intensity,
                     Function<BlockPos, Exposure> probe) {
            long dt = tick == Long.MIN_VALUE ? 1 : Math.min(300, now - tick);
            tick = now;
            var c = site.center();
            double dx = eye.x - c.x, dz = eye.z - c.z, flat = Math.hypot(dx, dz);
            double angle = Math.atan2(dz, dx);
            double altitude = Math.max(0., eye.y - c.y);
            double ratio = flat / Math.max(1., Math.hypot(flat, altitude));
            var layers = MillenniumGeometry.LAYERS;
            int grade = site.work().grade();
            keep = outer.shell(c, layers.get(0).radius(), angle, ratio, dt, intensity, probe);
            if (grade >= 2) keep |= middle.shell(c, layers.get(1).radius(), angle, ratio, dt, intensity, probe);
            if (grade >= 3) keep |= inner.shell(c, layers.get(2).radius(), angle, ratio, dt, intensity, probe);
            if (grade >= 4) keep |= cage.shell(c, MillenniumGeometry.CAGE_RADIUS, angle, ratio, dt, intensity, probe);
            if (grade < 5) return;
            keep |= latitude.sample(c, MillenniumLatitude.RADIUS, MillenniumLatitude.HEIGHT + MillenniumLatitude.HALF_HEIGHT,
                    angle, dt, intensity, probe);
            // The controller sits in the open ±6° sector. Probe the nearest actual socket there.
            double front = Math.atan2(site.front().getStepZ(), site.front().getStepX());
            double offset = Math.IEEEremainder(angle - front, Math.TAU);
            if (Math.abs(offset) < Math.toRadians(6)) angle = front + Math.copySign(Math.toRadians(9), offset);
            keep |= belt.sample(c, Math.clamp(flat, 131., 144.), MillenniumRing.HALF_HEIGHT, angle, dt, intensity, probe);
        }
    }

    // Keep water in eight world sectors, independent of animated panel identity and the camera.
    // The visible sector samples the nearest surface, falling back only for missing terrain.
    private static final class Band {
        private static final int SECTORS = 8;
        private static final double STEP = Math.TAU / SECTORS;
        private final float[] stored = new float[SECTORS];
        private float rain, water;

        boolean shell(Vec3 center, float radius, double angle, double ratio, long dt, float intensity,
                      Function<BlockPos, Exposure> probe) {
            double r = radius * Math.min(.95, ratio);
            return sample(center, r, Math.sqrt(radius * radius - r * r), angle, dt, intensity, probe);
        }

        boolean sample(Vec3 center, double radius, double height, double angle, long dt, float intensity,
                       Function<BlockPos, Exposure> probe) {
            int nearest = Math.floorMod((int) Math.round(angle / STEP), SECTORS);
            int best = SECTORS;
            rain = water = 0;
            boolean keep = false;
            for (int i = 0; i < SECTORS; i++) {
                Exposure state = Exposure.DRY;
                if (intensity > 0) {
                    double az = i == nearest ? angle : i * STEP;
                    var pos = BlockPos.containing(center.x + radius * Math.cos(az), Math.ceil(center.y + height),
                            center.z + radius * Math.sin(az));
                    state = probe.apply(pos);
                }
                float incoming = state == Exposure.RAIN ? intensity : 0;
                // Six seconds to fill and twelve to drain. Fractional precipitation blends both rates.
                stored[i] = Math.clamp(stored[i] + dt * (incoming / 120f - (1f - incoming) / 240f), 0f, 1f);
                if (stored[i] < 1e-5f) stored[i] = 0;
                keep |= incoming > 0 || stored[i] > 0;
                int distance = Math.abs(i - nearest);
                distance = Math.min(distance, SECTORS - distance);
                if (distance < best && state != Exposure.UNLOADED) {
                    best = distance;
                    rain = incoming;
                    water = stored[i];
                }
            }
            return keep;
        }
    }
}
