package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.client.ShanhaiRingHelper;
import com.gtladd.gtladditions.utils.CommonUtils;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrimordialRingFacesTest {
    private static final int ALL = (1 << Direction.values().length) - 1;

    @Test void facesFollowTheRenderedBasisNotTheLoaderVariableNames() {
        for (Direction dir : Direction.values()) {
            String[][] ring = {{"   ", "   ", "   "}, {"   ", " C ", "   "}, {"   ", "   ", "   "}};
            int x = 1 + dir.getStepX(), y = 1 - dir.getStepY(), z = 1 + dir.getStepZ();
            ring[x][y] = new StringBuilder(ring[x][y]).replace(z, z + 1, "C").toString();
            assertEquals(ALL ^ (1 << dir.ordinal()),
                    PrimordialOmegaEngineRingBuffer.visibleMask(ring, 1, 1, 1, true), dir.toString());
            assertEquals(ALL ^ (1 << dir.getOpposite().ordinal()),
                    PrimordialOmegaEngineRingBuffer.visibleMask(ring, x, y, z, true), dir.toString());
            assertEquals(ALL, PrimordialOmegaEngineRingBuffer.visibleMask(ring, 1, 1, 1, false));
        }
    }

    @Test void physicalCenterAndAtRestMeshMatchEveryCellForAllFourFacings() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var center = CommonUtils.INSTANCE.getRotatedRenderPosition(Direction.EAST, facing, -122, 0, 0);
            var rotation = com.mojang.math.Axis.YP.rotationDegrees(AbstractRingRenderer.yaw(facing));
            int samples = 0;
            for (String[][] ring : ShanhaiRingHelper.ringPatterns()) {
                var origin = PrimordialOmegaEngineRingBuffer.origin(ring);
                var physical = CommonUtils.INSTANCE.getRotatedRenderPosition(Direction.EAST, facing,
                        ring.length == 94 ? -123 : -122, 0, 0);
                for (int l = 0; l < ring.length; l++) {
                    for (int r = 0; r < ring[l].length; r++) {
                        String row = ring[l][r];
                        for (int c = 0; c < row.length(); c++) {
                            if (row.charAt(c) == ' ') continue;
                            var local = CommonUtils.INSTANCE.getRotatedRenderPosition(Direction.WEST, facing,
                                    l - ring.length / 2, ring[0].length / 2 - r, c - row.length() / 2);
                            var rendered = new Vector3f((float) origin.x + l + 0.5f,
                                    (float) origin.y - r + 0.5f, (float) origin.z + c + 0.5f).rotate(rotation);
                            assertEquals(physical.x + local.x - .5, center.x + rendered.x, 1e-4);
                            assertEquals(physical.y + local.y - .5, center.y + rendered.y, 1e-4);
                            assertEquals(physical.z + local.z - .5, center.z + rendered.z, 1e-4);
                            samples++;
                        }
                    }
                }
            }
            assertEquals(18334, samples);
        }
    }

    @Test void unsupportedPosesRetainTheOriginalBlocks() {
        for (Direction front : Direction.Plane.HORIZONTAL) {
            int supported = 0;
            for (Direction roll : Direction.Plane.HORIZONTAL) {
                if (ShanhaiRingHelper.supportsOmegaPose(front, roll, false)) supported++;
                assertEquals(false, ShanhaiRingHelper.supportsOmegaPose(front, roll, true));
            }
            assertEquals(1, supported, "One upright representation per facing");
        }
        assertEquals(false, ShanhaiRingHelper.supportsOmegaPose(Direction.UP, Direction.WEST, false));
    }

    @Test void raggedRowsAndDifferentMaterialsNeverPunchHoles() {
        String[][] ring = {{"C", "", "C"}, {"DD"}};
        assertEquals(ALL, PrimordialOmegaEngineRingBuffer.visibleMask(ring, 0, 0, 0, true));
        assertEquals(ALL, PrimordialOmegaEngineRingBuffer.visibleMask(ring, 0, 2, 0, true));
        assertEquals(ALL ^ (1 << Direction.SOUTH.ordinal()),
                PrimordialOmegaEngineRingBuffer.visibleMask(ring, 1, 0, 0, true));
    }
}
