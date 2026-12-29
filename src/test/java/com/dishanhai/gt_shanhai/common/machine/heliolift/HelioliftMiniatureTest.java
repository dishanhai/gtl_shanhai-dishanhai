package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMiniatureBlock.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftMiniatureTest {
    @Test
    void bothServiceBaysAndThePolarSpireCanBeSelectedButOnlyTheBaseIsSolid() {
        assertEquals(3.0 / 16, BASE.max(Direction.Axis.Y));
        for (double x : new double[]{.045, .955}) {
            Vec3 start = new Vec3(x, .60, -1);
            Vec3 end = new Vec3(x, .60, .5);
            assertNotNull(OUTLINE.clip(start, end, BlockPos.ZERO));
            assertNull(BASE.clip(start, end, BlockPos.ZERO));
        }
        assertNotNull(OUTLINE.clip(new Vec3(.5, .934, -1), new Vec3(.5, .934, .5), BlockPos.ZERO));
        assertNull(OUTLINE.clip(new Vec3(.5, .97, -1), new Vec3(.5, .97, .5), BlockPos.ZERO));
    }
}
