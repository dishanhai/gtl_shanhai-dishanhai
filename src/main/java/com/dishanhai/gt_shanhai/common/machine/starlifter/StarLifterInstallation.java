package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

public final class StarLifterInstallation {
    public static final float DEFAULT_RADIUS = StarLifterGeometry.DEFAULT_RADIUS;
    public static final float MIN_RADIUS = 12.0f;
    public static final float MAX_RADIUS = 128.0f;

    private final String name;
    private final Vec3 center;
    private final float radius;
    private final float heading;
    private final long startTick;
    private final AABB bounds;
    private final BlockPos centerBlock;
    private StarLifterCollision.Frame collision;
    private volatile StarLifterVisualState visual;
    private volatile StarLifterMaterialState materials;
    private StarLifterMaterialIndex materialIndex;
    private long[] fixtureChunks;
    private PhaseCorrection correction;

    private record PhaseCorrection(double tick, double angle, double speed) {
        double sample(double time, boolean derivative) {
            return time - tick > 72 ? 0 : StarLifterRust.reconcile(time - tick, angle, speed, derivative);
        }
    }

    public StarLifterInstallation(String name, Vec3 center, float radius, float heading, long startTick) {
        if (name.isEmpty() || name.length() > 64 || !Double.isFinite(center.x) || !Double.isFinite(center.y)
                || !Double.isFinite(center.z) || !Float.isFinite(radius) || radius < MIN_RADIUS || radius > MAX_RADIUS
                || !Float.isFinite(heading) || heading < -180 || heading > 180) {
            throw new IllegalArgumentException("Invalid Star Lifter installation");
        }
        this.name = name;
        this.center = center;
        this.centerBlock = BlockPos.containing(center);
        this.radius = radius;
        this.heading = heading;
        this.startTick = startTick;
        this.visual = isController() ? StarLifterVisualState.IDLE
                : new StarLifterVisualState(StarLifterVisualState.Mode.RUNNING, startTick, false);
        this.bounds = boundsAt(center, radius);
    }

    static AABB boundsAt(Vec3 center, float radius) {
        double extent = radius * (StarLifterGeometry.OUTER_RADIUS + .04);
        return new AABB(center.subtract(extent, extent, extent), center.add(extent, extent, extent));
    }

    public String name() { return name; }
    public Vec3 center() { return center; }
    public float radius() { return radius; }
    public float heading() { return heading; }
    public long startTick() { return startTick; }
    public AABB bounds() { return bounds; }
    public StarLifterVisualState visual() { return visual; }
    public StarLifterMaterialState materials() { return materials; }

    public void setMaterials(StarLifterMaterialState materials) { this.materials = materials; }

    BlockPos controllerPosition() { return BlockPos.of(Long.parseLong(name.substring("controller:".length()))); }

    StarLifterMaterialState refreshMaterials(ServerLevel level, int controllerTier) {
        if (materialIndex == null) materialIndex = new StarLifterMaterialIndex(level, this, controllerTier);
        materials = materialIndex.snapshot(materials, this, controllerTier, visual.engineeringTier(), level.getGameTime());
        return materials;
    }

    void materialChanged(BlockPos pos, BlockState state) {
        if (materialIndex != null) materialIndex.changed(this, pos, state);
    }

    public boolean fixedMaterialsLoaded(Level level) {
        if (fixtureChunks == null) {
            var chunks = new LongOpenHashSet();
            for (var cell : StarLifterMaterialLayout.fixtures()) {
                var pos = StarLifterStructure.materialWorld(this, cell.pos());
                chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            }
            fixtureChunks = chunks.toLongArray();
        }
        for (long chunk : fixtureChunks) {
            if (!level.hasChunk((int) chunk, (int) (chunk >>> 32))) return false;
        }
        return true;
    }

    public boolean usesOriginalMaterials() {
        return isController() && visual.engineeringTier() == 1;
    }

    public double ringTicks(double tick) {
        if (!isController()) return tick - startTick;
        return visual.ringTicks(tick) + (correction == null ? 0 : correction.sample(tick, false));
    }

    void acceptVisual(StarLifterVisualState next, double tick) {
        if (!visual.lifecycle().equals(next.lifecycle())) {
            double angle = ringTicks(tick) - next.ringTicks(tick);
            double speed = visual.ringSpeed(tick) - next.ringSpeed(tick)
                    + (correction == null ? 0 : correction.sample(tick, true));
            correction = Math.abs(angle) + Math.abs(speed) > .001 ? new PhaseCorrection(tick, angle, speed) : null;
        }
        setVisual(next);
    }

    void reconcileSnapshot(StarLifterInstallation previous, double tick) {
        if (!isController() || startTick != previous.startTick || !center.equals(previous.center)
                || radius != previous.radius || heading != previous.heading) return;
        if (visual.lifecycle().equals(previous.visual.lifecycle())) {
            correction = previous.correction;
        } else if (Double.isFinite(tick)) {
            var next = visual;
            correction = previous.correction;
            visual = previous.visual;
            acceptVisual(next, tick);
        }
    }

    public void setVisual(StarLifterVisualState visual) {
        this.visual = visual;
        collision = null;
    }

    public boolean isController() { return name.startsWith("controller:"); }

    BlockPos centerBlock() { return centerBlock; }

    public void forEachShellSection(LongConsumer visitor) {
        StarLifterStructure.forEachShellSection(this, visitor);
    }

    StarLifterCollision.Frame collision(long gameTime) {
        if (collision == null || collision.gameTime() != gameTime) {
            collision = new StarLifterCollision.Frame(this, gameTime);
        }
        return collision;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Name", name);
        tag.putDouble("X", center.x);
        tag.putDouble("Y", center.y);
        tag.putDouble("Z", center.z);
        tag.putFloat("Radius", radius);
        tag.putFloat("Heading", heading);
        tag.putLong("StartTick", startTick);
        return tag;
    }

    static StarLifterInstallation load(CompoundTag tag) {
        return new StarLifterInstallation(tag.getString("Name"),
                new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")),
                tag.getFloat("Radius"), tag.getFloat("Heading"), tag.getLong("StartTick"));
    }
}
