package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterMiniatureTest {
    @Test
    void projectionIsVisibleButThePedestalKeepsOneBlockCollision() {
        assertEquals("dynamic", StarLifterMiniatureBlock.DYNAMIC.getName());
        assertEquals(3.0 / 16, StarLifterMiniatureBlock.BASE.max(Direction.Axis.Y));
        Vec3 far = new Vec3(0.05, 0.59, -1);
        Vec3 near = new Vec3(0.05, 0.59, 0.5);
        assertNotNull(StarLifterMiniatureBlock.OUTLINE.clip(far, near, BlockPos.ZERO));
        assertNull(StarLifterMiniatureBlock.BASE.clip(far, near, BlockPos.ZERO));
        // The third inner ring stands upright at tick zero, with the highest rib at 15.66/16.
        assertNotNull(StarLifterMiniatureBlock.OUTLINE.clip(
                new Vec3(.5, .978, -1), new Vec3(.5, .978, .5), BlockPos.ZERO));
        assertNull(StarLifterMiniatureBlock.OUTLINE.clip(
                new Vec3(.5, .995, -1), new Vec3(.5, .995, .5), BlockPos.ZERO));
    }

    @Test
    void placementAndPausePreserveTheAnimationPhase() {
        var playback = new StarLifterMiniatureBlockEntity.Playback(0, 0).rebase(1_000, false);
        assertEquals(0.25, playback.tick(1_000.25, true));
        var paused = playback.rebase(1_080, true);
        assertEquals(80, paused.tick(90_000, false));
        var resumed = paused.rebase(90_000, false);
        assertEquals(84.5, resumed.tick(90_004.5, true));
    }

    @Test
    void malformedTimestampsCannotInjectNegativeProgress() {
        var tag = new CompoundTag();
        assertEquals(new StarLifterMiniatureBlockEntity.Playback(0, 0),
                StarLifterMiniatureBlockEntity.Playback.read(tag));
        tag.putLong("AnimationTicks", -10);
        tag.putLong("AnimationAnchor", -100);
        assertEquals(new StarLifterMiniatureBlockEntity.Playback(0, 0),
                StarLifterMiniatureBlockEntity.Playback.read(tag));
    }
}
