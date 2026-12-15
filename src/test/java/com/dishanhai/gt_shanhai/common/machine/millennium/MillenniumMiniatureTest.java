package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMiniatureBlockEntity.Playback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMiniatureBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumMiniatureTest {
    @Test
    void projectionCanBeSelectedWithoutBlockingMovement() {
        assertEquals("dynamic", DYNAMIC.getName());
        assertEquals(3.0 / 16, BASE.max(Direction.Axis.Y));
        Vec3 far = new Vec3(0.05, 0.59, -1);
        Vec3 near = new Vec3(0.05, 0.59, 0.5);
        assertNotNull(OUTLINE.clip(far, near, BlockPos.ZERO));
        assertNull(BASE.clip(far, near, BlockPos.ZERO));
        assertNotNull(OUTLINE.clip(new Vec3(0.5, 0.86, -1), new Vec3(0.5, 0.86, 0.5), BlockPos.ZERO));
    }

    @Test
    void placementAndResumeDoNotCountTimeSpentPaused() {
        Playback placed = new Playback(0, 0).rebase(1_000, false);
        assertEquals(0.25, placed.tick(1_000.25, true));
        Playback paused = placed.rebase(1_080, true);
        assertEquals(80, paused.tick(90_000, false));
        Playback resumed = paused.rebase(90_000, false);
        assertEquals(80, resumed.tick(90_000, true));
        assertEquals(84.5, resumed.tick(90_004.5, true));
        assertEquals(84, resumed.rebase(90_004, true).tick(120_000, false));
    }

    @Test
    void nbtPreservesBothPausedAndRunningPhasesAcrossChunkReloads() {
        long now = 5_000_000_000L;
        Playback paused = new Playback(0, now).rebase(now + 20, true);
        CompoundTag tag = new CompoundTag();
        paused.write(tag);
        assertEquals(20, Playback.read(tag).tick(now + 300, false));
        Playback.read(tag).rebase(now + 300, false).write(tag);
        assertEquals(80.5, Playback.read(tag).tick(now + 360.5, true));
    }

    @Test
    void reducedMotionOrEarlierTimeUsesTheLastAnchorWithoutChangingPlayback() {
        Playback running = new Playback(45, 1_000);
        assertEquals(45, running.tick(0, true));
        assertEquals(45, running.tick(995.25, true));
        assertEquals(45, running.tick(Double.NaN, true));
        assertEquals(45, running.tick(Double.POSITIVE_INFINITY, true));
        assertEquals(46, running.tick(1_001, true));
    }

    @Test
    void malformedOrMissingTimestampsCannotInjectNegativeProgress() {
        CompoundTag tag = new CompoundTag();
        assertEquals(new Playback(0, 0), Playback.read(tag));
        tag.putLong("AnimationTicks", 500);
        tag.putString("AnimationAnchor", "invalid");
        assertEquals(new Playback(0, 0), Playback.read(tag));
        tag.putLong("AnimationTicks", -10);
        tag.putLong("AnimationAnchor", -100);
        assertEquals(new Playback(0, 0), Playback.read(tag));
    }
}
