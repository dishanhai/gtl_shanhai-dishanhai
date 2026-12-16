package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude.*;
import static org.junit.jupiter.api.Assertions.*;

final class MillenniumLatitudeTest {
    private static final BlockPos HOST = new BlockPos(-3_250_120, 165, 17_396_029);
    private static final long START = 90_000_000;

    @Test
    void closedBandsShareEdgesAndClearTheInclinedShieldsEvenAtTheInnerChord() {
        assertEquals(192, SEGMENTS);
        assertEquals(120f, RADIUS);
        assertEquals(42f, HEIGHT);
        assertEquals(2.5f, 2 * HALF_WIDTH);
        assertEquals(1.25f, 2 * HALF_HEIGHT);
        assertEquals(2 * SEGMENTS, SECTIONS.size());
        for (int ring = 0; ring < 2; ring++) {
            float y = ring == 0 ? HEIGHT : -HEIGHT;
            for (int i = 0; i < SEGMENTS; i++) {
                var top = SECTIONS.get(ring * SEGMENTS + i).top();
                var next = SECTIONS.get(ring * SEGMENTS + (i + 1) % SEGMENTS).top();
                assertEquals(4, top.size());
                assertEquals(top.get(2), next.get(1));
                assertEquals(top.get(3), next.get(0));
                double a = Math.TAU * (i + .5) / SEGMENTS;
                for (int j = 0; j < 4; j++) {
                    var p = top.get(j);
                    assertEquals(y + HALF_HEIGHT, p.y());
                    assertEquals(RADIUS + (j == 0 || j == 3 ? -HALF_WIDTH : HALF_WIDTH), Math.hypot(p.x(), p.z()), 1e-5);
                    var across = new Vector3f(top.get((j + 1) % 4)).sub(p);
                    var along = new Vector3f(top.get((j + 2) % 4)).sub(p);
                    assertTrue(across.cross(along).y > 0);
                    double projected = p.x() * Math.cos(a) - p.z() * Math.sin(a);
                    // 内沿弦心比两个端点更靠近星心。两道环与倾斜护罩之间都留有 0.68 格净空。
                    assertTrue(Math.hypot(projected, HEIGHT - HALF_HEIGHT) - 125.05 > .68);
                }
            }
        }
    }

    @Test
    void topBottomAndSeamsStaySolidWhileWalkingAcrossTheJointRemainsFree() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            for (float y : new float[]{HEIGHT, -HEIGHT}) {
                for (double i : new double[]{0, .5, 48, 96, 144, SEGMENTS - .5}) {
                    double angle = i * Math.TAU / SEGMENTS;
                    var mid = site.center().add(RADIUS * Math.cos(angle), y, -RADIUS * Math.sin(angle));
                    for (int side : new int[]{1, -1}) {
                        var body = AABB.ofSize(mid.add(0, side * (HALF_HEIGHT + .9 + 1), 0), .6, 1.8, .6);
                        var path = body.expandTowards(0, -2 * side, 0);
                        var shape = MillenniumCollision.shape(site, START + 1921, path);
                        assertEquals(-side, shape.collide(Direction.Axis.Y, body, -2 * side), 1e-6);
                        var stopped = body.move(0, -side, 0);
                        assertEquals(0, shape.collide(Direction.Axis.Y, stopped, -.25 * side), 1e-6);
                        assertEquals(.6, shape.collide(Direction.Axis.X, stopped, .6), 1e-6);
                        assertEquals(-.6, shape.collide(Direction.Axis.Z, stopped, -.6), 1e-6);
                    }
                }
                var boat = AABB.ofSize(site.center().add(RADIUS, y + HALF_HEIGHT + .25, 0), 1.375, .5, 1.375);
                assertTrue(MillenniumCollision.supportsBoat(List.of(site), START, boat));
                assertFalse(MillenniumCollision.supportsBoat(List.of(site), START, boat.move(0, .1, 0)));
            }
        }
    }

    @Test
    void fastRadialTravelStopsAtTheRenderedChordFromEitherSide() {
        double slope = Math.tan(Math.PI / SEGMENTS);
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            for (float y : new float[]{HEIGHT, -HEIGHT}) for (int side : new int[]{1, -1}) {
                double edge = RADIUS + side * HALF_WIDTH;
                var body = AABB.ofSize(site.center().add(edge + side * 1.25, y, -1.8), .25, .25, .25);
                assertTrue(MillenniumCollision.shape(site, START, body).isEmpty());
                var shape = MillenniumCollision.shape(site, START, body.expandTowards(-side * 5, 0, 0));
                // The leading corner touches x = edge + z * tan(π / SEGMENTS).
                double expected = -side * 1.125 + (-1.8 + side * .125) * slope;
                double travel = shape.collide(Direction.Axis.X, body, -side * 5);
                assertEquals(expected, travel, 3e-5);
                var stopped = body.move(travel, 0, 0);
                assertEquals(0, shape.collide(Direction.Axis.X, stopped, -side), 1e-6);
                assertEquals(side, shape.collide(Direction.Axis.X, stopped, side), 1e-6);
            }
        }
    }

    @Test
    void ignitionEjectsAnEmbeddedPlayerAcrossTheClosingSeamWithoutTangentialJitter() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            for (float y : new float[]{HEIGHT, -HEIGHT}) for (double dy : new double[]{-.25, 0, .25}) {
                var body = AABB.ofSize(site.center().add(RADIUS, y + dy, 0), .6, 1.8, .6);
                assertNull(MillenniumCollision.sweep(site, START - 1, body));
                assertFalse(MillenniumCollision.shape(site, START, body).isEmpty());
                for (int i = 0; i < 4; i++) {
                    var motion = MillenniumCollision.sweep(site, START + i, body);
                    if (motion == null) break;
                    var delta = motion.offset();
                    assertEquals(0, delta.horizontalDistance(), 1e-6);
                    assertTrue(delta.length() > 0 && delta.length() <= .650001);
                    if (dy != 0) assertTrue(delta.y * dy > 0);
                    body = body.move(delta);
                }
                assertTrue(MillenniumCollision.shape(site, START + 4, body).isEmpty());
                assertNull(MillenniumCollision.sweep(site, START + 4, body));
            }
        }
    }
}
