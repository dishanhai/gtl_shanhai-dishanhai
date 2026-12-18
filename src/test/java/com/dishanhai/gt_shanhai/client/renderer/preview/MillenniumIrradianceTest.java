package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumIrradianceTest {
    private final MillenniumIrradiance lights = new MillenniumIrradiance();

    @Test void axisAndGuideFollowTheControllerAtWorldBorder() {
        for (var front : List.of(Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH)) {
            lights.clear();
            var site = new MillenniumWorld.Installation(new BlockPos(29_999_100, 140, -29_999_100),
                    front, 0, MillenniumWork.idle(6, "c"));
            var eye = site.center().add(12.25, -8.625, -118.875);
            lights.add(site, site.center().subtract(eye), 135, false);
            var v = new Vector4f();
            assertEquals(new Vector4f(-12.25f, 8.625f, 118.875f, 6), lights.centers.getColumn(0, v));
            assertEquals(new Vector4f(front.getStepX(), front.getStepZ(), (float) Math.PI / 4, 0),
                    lights.tracks.getColumn(0, v));
            var outer = new Matrix4f().rotationY((float) Math.toRadians(site.heading()))
                    .rotate(MillenniumGeometry.LAYERS.getFirst().orientation(135));
            assertEquals(new Vector4f(outer.m10(), outer.m11(), outer.m12(), 2), lights.axes.getColumn(0, v));
        }
    }

    @Test void nearestFourRetainTheirOwnStageAndMotionAndClearBetweenFrames() {
        for (int i : new int[]{5, 1, 4, 6, 2, 3}) {
            var site = new MillenniumWorld.Installation(BlockPos.ZERO, Direction.SOUTH, 0,
                    MillenniumWork.idle(i, "off"));
            lights.add(site, new Vec3(0, -i*20, 0), i*15, i == 2);
        }
        assertEquals(4, lights.count());
        var grades = new HashSet<Integer>();
        for (int i = 0; i < lights.count(); i++) {
            var center = lights.centers.getColumn(i, new Vector4f());
            int grade = (int) center.w;
            grades.add(grade);
            assertEquals(-grade*20f, center.y);
            assertEquals(grade == 2 ? -1f : MillenniumConduit.sweep(grade*15), lights.tracks.getColumn(i, center).z);
        }
        assertEquals(Set.of(1, 2, 3, 4), grades);
        lights.clear();
        assertEquals(0, lights.count());
    }
}
