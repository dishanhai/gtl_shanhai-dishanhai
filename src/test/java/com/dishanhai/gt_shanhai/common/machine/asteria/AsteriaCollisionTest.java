package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaCollisionTest {
    private static final AsteriaLayout NORTH = AsteriaLayout.at(new BlockPos(-146, 156, 261), Direction.NORTH);
    private static final Vec3 CENTER = Vec3.atCenterOf(NORTH.center());

    private static AABB player(double x, double y, double z) {
        return new AABB(x - .3, y, z - .3, x + .3, y + 1.8, z + .3);
    }

    private static double move(AsteriaCollision pose, AABB body, double dx) {
        var hits = pose.append(body.expandTowards(dx, 0, 0), List.of());
        return Shapes.collide(Direction.Axis.X, body, hits, dx);
    }

    @Test void screenshotPositionIsSolidEvenWhereTheConstructionBillIsHollow() {
        var pose = new AsteriaCollision(NORTH, 0);
        var inside = new BlockPos(-69,185,271);
        assertEquals(-1, NORTH.material(inside));
        assertFalse(pose.append(new AABB(inside), List.of()).isEmpty());
        var fromWest = player(-90.5,185,271.5);
        var fromEast = player(-35.5,185,271.5);
        assertEquals(-77.3, fromWest.getCenter().x + move(pose, fromWest, 60), 1e-6);
        assertEquals(-47.7, fromEast.getCenter().x + move(pose, fromEast, -60), 1e-6);
        var open = player(-172,185,403.5);
        assertEquals(60, move(pose, open, 60));
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH","SOUTH","EAST","WEST"})
    void rotationsKeepBothHullsButLeaveBridgeAndEmptySpaceToVanilla(Direction front) {
        var layout = new AsteriaLayout(NORTH.center(), front);
        var sentinel = List.of(Shapes.block());
        for (int ticks : new int[]{0, 1, 73, 900, 1439, 1440, 3599, 3600, 7200}) {
            var pose = new AsteriaCollision(layout, ticks);
            assertSame(sentinel, pose.append(new AABB(layout.controller()), sentinel));
            assertSame(sentinel, pose.append(AsteriaPlatform.bounds(layout), sentinel));
            assertSame(sentinel, pose.append(new AABB(layout.center()), sentinel));
            var equator = new Vector3f(0, -11, 125).rotateY((float) (ticks * Math.TAU / 3600));
            var oblique = new Vector3f(-77,18,132).rotateAxis((float) (-ticks * Math.TAU / 1440),
                    -.70062927f, .5f, -.50903696f);
            for (var point : new Vector3f[]{equator, oblique}) {
                point.rotateY((float) Math.toRadians(-front.toYRot()));
                var center = CENTER.add(point.x,point.y,point.z);
                List<VoxelShape> result = pose.append(AABB.ofSize(center,.2,.2,.2), sentinel);
                assertTrue(result.size() > 1, front + " at " + ticks + " " + point);
                assertSame(sentinel.getFirst(), result.getFirst());
            }
        }
    }

    @Test void rotatingCornersClearBothSidesOfEachRingThroughAFullTurn() {
        var layout = new AsteriaLayout(new BlockPos(256,152,256), Direction.SOUTH);
        for (double[] start : new double[][]{{330.5,152,256.5,60}, {390.5,152,256.5,-60},
                {202.5,170,388.5,-56}, {146.5,170,388.5,56}}) {
            var old = new AsteriaCollision(layout, 0);
            var body = player(start[0], start[1], start[2]);
            body = body.move(move(old, body, start[3]), 0, 0);
            boolean pushed = false;
            for (int tick = 1; tick <= 3600; tick++) {
                var next = new AsteriaCollision(layout, tick);
                var shift = next.displacement(body);
                if (shift.lengthSqr() > 0) {
                    assertTrue(shift.length() < .78);
                    pushed = true;
                    // Vanilla clips Y first, then the longer horizontal component against the old hull.
                    var path = old.append(body.expandTowards(shift), List.of());
                    body = body.move(0, Shapes.collide(Direction.Axis.Y, body, path, shift.y), 0);
                    boolean zFirst = Math.abs(shift.z) > Math.abs(shift.x);
                    if (zFirst) body = body.move(0, 0, Shapes.collide(Direction.Axis.Z, body, path, shift.z));
                    body = body.move(Shapes.collide(Direction.Axis.X, body, path, shift.x), 0, 0);
                    if (!zFirst) body = body.move(0, 0, Shapes.collide(Direction.Axis.Z, body, path, shift.z));
                }
                assertTrue(next.append(body.deflate(1e-6), List.of()).isEmpty(), start[0] + " at " + tick);
                old = next;
            }
            assertTrue(pushed);
        }
    }

    @Test void aMovingRimPushesAStationaryBodyClearWithoutLeavingAnInvisibleWall() {
        var old = new AsteriaCollision(NORTH, 0);
        var next = new AsteriaCollision(NORTH, 1);
        var left = player(-90.5,185,271.5);
        var right = player(-35.5,185,271.5);
        boolean pushed = false;
        for (var body : List.of(left.move(move(old, left, 60),0,0), right.move(move(old, right, -60),0,0))) {
            if (next.append(body.deflate(1e-6), List.of()).isEmpty()) continue;
            var shift = next.displacement(body);
            assertTrue(shift.length() > 0 && shift.length() < .78);
            assertTrue(next.append(body.move(shift), List.of()).isEmpty());
            pushed = true;
        }
        assertTrue(pushed);
        // A raised workshop on the main ring moves away, unlike the continuous belt beneath it.
        var later = new AsteriaCollision(NORTH, 900);
        var tip = AABB.ofSize(CENTER.add(45,30,95), .5,.5,.5);
        assertFalse(old.append(tip, List.of()).isEmpty());
        assertTrue(later.append(tip, List.of()).isEmpty());
    }
}
