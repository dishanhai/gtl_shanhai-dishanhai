package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumPlatformTest {
    private static final BlockPos CONTROL = new BlockPos(-3_250_120, 165, 17_396_029);
    private static final double TOP = 165.5 - 7.75 + .53;

    private static AABB body(Direction front, double x, double z, double feet) {
        var right = front.getClockWise();
        var point = Vec3.atCenterOf(CONTROL).add((1.5 + x) * front.getStepX() + z * right.getStepX(), 0,
                (1.5 + x) * front.getStepZ() + z * right.getStepZ());
        return new AABB(point.x - .3, feet, point.z - .3, point.x + .3, feet + 1.8, point.z + .3);
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void fallsOntoTheDeckAndCanWalkAcrossItsCentreWithoutHittingTheFourCorners(Direction front) {
        var site = new MillenniumWorld.Installation(CONTROL, front, 10, MillenniumWork.idle(1, "off"));
        var falling = body(front, 0, 0, TOP + 2.125);
        assertTrue(MillenniumPlatform.collision(site, falling).isEmpty());
        var platform = MillenniumPlatform.collision(site, falling.expandTowards(0, -3, 0));
        assertFalse(platform.isEmpty());
        double dy = platform.collide(Direction.Axis.Y, falling, -3);
        assertEquals(-2.125, dy, 1e-9);
        var standing = falling.move(0, dy, 0);
        assertTrue(MillenniumPlatform.collision(site, standing).isEmpty());
        assertTrue(MillenniumPlatform.supports(site, standing));
        assertTrue(MillenniumPlatform.supports(site, standing.move(0, 1e-8, 0)));
        assertFalse(MillenniumPlatform.supports(site, standing.move(0, .001, 0)));
        assertFalse(MillenniumPlatform.supports(site, standing.move(0, -.001, 0)));
        assertEquals(3, platform.collide(Direction.Axis.X, standing, 3));
        assertEquals(-3, platform.collide(Direction.Axis.Z, standing, -3));
        assertFalse(MillenniumCollision.supportsBoat(List.of(site), 9, standing));
        assertTrue(MillenniumCollision.supportsBoat(List.of(site), 10, standing));
        assertFalse(MillenniumCollision.supportsBoat(List.of(site), 10, standing.move(0, -.01, 0)));
        assertTrue(MillenniumPlatform.collision(site, new AABB(CONTROL)).isEmpty());
        for (int side : new int[] {-1, 1}) {
            assertTrue(MillenniumPlatform.supports(site, body(front, 0, side * 8.75, TOP)));
            assertTrue(MillenniumPlatform.collision(site, body(front, side * 8.5, 0, TOP - 1)).isEmpty());
            for (int end : new int[] {-1, 1}) {
                var corner = body(front, side * 7, end * 10.5, TOP - 1);
                assertTrue(MillenniumPlatform.collision(site, corner).isEmpty());
                assertFalse(MillenniumPlatform.supports(site, corner.move(0, 1, 0)));
            }
        }
    }

    @Test
    void theThinPanelHoopAndTwelveClampsHaveSeparateUndersides() {
        var front = Direction.EAST;
        var site = new MillenniumWorld.Installation(CONTROL, front, 10, MillenniumWork.idle(4, "off"));
        var foot = body(front, 0, 0, TOP - 1.8 - .163 - .5);
        var platform = MillenniumPlatform.collision(site, foot.expandTowards(0, 1, 0));
        assertEquals(.5, platform.collide(Direction.Axis.Y, foot, 1), 1e-9);
        double a = Math.PI / 12;
        var hoop = body(front, 7.75 * .92 * Math.cos(a), 11.5 * .92 * Math.sin(a), TOP - 1.8 - 1.635);
        assertEquals(.5, platform.collide(Direction.Axis.Y, hoop, 1), 1e-9);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.TAU / 12;
            double x = 7.75 * Math.cos(angle), z = 11.5 * Math.sin(angle);
            var standing = body(front, x, z, TOP + .105);
            assertTrue(MillenniumPlatform.supports(site, standing));
            assertFalse(MillenniumPlatform.supports(site, standing.move(0, -.105, 0)));
            var under = body(front, x, z, TOP - 1.8 - 1.665);
            assertEquals(.5, platform.collide(Direction.Axis.Y, under, 1), 1e-9);
        }
    }

    @Test
    void theFirstRetractingSectorRetiresTheWholeDeckEvenWhilePaused() {
        var query = body(Direction.NORTH, 0, 0, TOP - .1);
        for (int grade = 1; grade <= 6; grade++) {
            var site = new MillenniumWorld.Installation(CONTROL, Direction.NORTH, 10, MillenniumWork.idle(grade, "off"));
            assertEquals(grade >= 5, MillenniumPlatform.collision(site, query).isEmpty());
        }
        for (String state : List.of("running", "paused")) {
            for (int tick = 0; tick < 80; tick++) {
                var order = new MillenniumWork(4, 5, "c2", tick, 80, state, 2, "", 0, "off");
                var site = new MillenniumWorld.Installation(CONTROL, Direction.NORTH, 10, order);
                assertEquals(tick >= 33, MillenniumPlatform.collision(site, query).isEmpty(), state + tick);
            }
        }
    }
}
