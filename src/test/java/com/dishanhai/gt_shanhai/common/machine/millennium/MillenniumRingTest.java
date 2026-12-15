package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class MillenniumRingTest {
    private static final long START = 120_000_000;
    private static final BlockPos HOST = new BlockPos(16_234_569, 162, -1_797_111);

    @Test
    void allExtrusionsAreConvexWithUpwardWindingAndRemainHorizontal() {
        assertEquals(57 * 3, MillenniumRing.ROTOR.size());
        assertEquals(4, MillenniumRing.STATION.size());
        for (var family : List.of(MillenniumRing.ROTOR, MillenniumRing.STATION)) {
            for (var piece : family) {
                var top = piece.top();
                for (int i = 0; i < top.size(); i++) {
                    var p = top.get(i);
                    var edge = new Vector3f(top.get((i + 1) % top.size())).sub(p);
                    for (var q : top) {
                        var cross = new Vector3f(edge).cross(new Vector3f(q).sub(p));
                        assertTrue(cross.y >= -1e-4, piece.part().name());
                    }
                    assertEquals(piece.height() / 2, p.y());
                    assertTrue(Math.hypot(p.x(), p.z()) <= MillenniumRing.RADIUS + 1e-4);
                    var moved = MillenniumRing.orientation(1_000_021.25).transform(p, new Vector3f());
                    assertEquals(p.y(), moved.y(), 1e-5);
                    assertEquals(p.length(), moved.length(), 1e-4);
                }
            }
        }
    }

    @Test
    void allEightSocketsStayAccessibleAndBothFixedSupportsRemainSolid() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            // 整条检修通道，含主机、上下左右和四角的正面净空。
            var aisle = new AABB(HOST).inflate(1, 1, 1).expandTowards(Vec3.atLowerCornerOf(front.getNormal()).scale(20));
            for (int tick = 0; tick < MillenniumRing.STEP_TICKS; tick++) {
                assertTrue(MillenniumCollision.shape(site, START + tick, aisle).isEmpty());
                for (var socket : MillenniumRing.STATION) {
                    var point = site.center().add(new Vec3(socket.center().rotateY((float) Math.toRadians(site.heading()))));
                    assertTrue(occupied(site, tick, point));
                }
            }
        }
    }

    @Test
    void aPanelArrivesFromTheSameDirectionWhenThePitchIndexWraps() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            for (int tick : new int[]{1, 29, 30, 31, 1799, 1800, 1801}) {
                // 板心前 2.36 度。上一刻的前缘尚未到达，这一刻应推向前方。
                double angle = Math.toRadians(site.heading() + 54 + (tick % 30 - 15) * .2 + 2.36);
                var point = site.center().add(136 * Math.cos(angle), 0, -136 * Math.sin(angle));
                assertFalse(occupied(site, tick - 1, point));
                assertTrue(occupied(site, tick, point));
                var motion = MillenniumCollision.sweep(site, START + tick, AABB.ofSize(point, .04, .04, .04));
                assertNotNull(motion);
                var forward = new Vec3(-Math.sin(angle), 0, -Math.cos(angle));
                assertTrue(motion.offset().dot(forward) > .16);
                assertEquals(0, motion.offset().y, 1e-5);
                assertTrue(motion.offset().length() < .4);
            }
        }
    }

    @Test
    void vanillaAxisResolverLetsPlayersWalkOnTheDeckButDropThroughTheOpening() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            var pivot = site.center().add(new Vec3(new Vector3f(0, 0, -136).rotateY((float) Math.toRadians(site.heading()))));
            var body = AABB.ofSize(pivot.add(0, 1.125 + .9, 0), .6, 1.8, .6);
            var range = body.inflate(.8, .15, .8);
            var surface = MillenniumCollision.shape(site, START + 15, range);
            assertFalse(surface.isEmpty());
            assertEquals(0., Shapes.collide(Direction.Axis.Y, body, List.of(surface), -.08), 1e-7);
            assertEquals(.61, Shapes.collide(Direction.Axis.X, body, List.of(surface), .61), 1e-7);
            assertEquals(-.45, Shapes.collide(Direction.Axis.Z, body, List.of(surface), -.45), 1e-7);
            var open = MillenniumCollision.shape(site, START + 30, body.expandTowards(0, -4, 0));
            assertEquals(-4., Shapes.collide(Direction.Axis.Y, body, List.of(open), -4.), 1e-7);
        }
    }

    @Test
    void aBoatNeedsActualContactAndLosesSupportAsTheGapPasses() {
        var site = new MillenniumWorld.Installation(HOST, Direction.EAST, START);
        var center = site.center().add(0, 1.125 + .25, -136);
        var body = AABB.ofSize(center, 1.375, .5, 1.375);
        for (int tick = 0; tick < MillenniumRing.STEP_TICKS; tick++) {
            double angle = Math.toRadians(90 + (tick - 15) * .2);
            var deck = site.center().add(136 * Math.cos(angle), 1.125, -136 * Math.sin(angle));
            var boat = AABB.ofSize(deck.add(0, .25, 0), 1.375, .5, 1.375);
            var surface = MillenniumCollision.shape(site, START + tick, boat.inflate(0, 3, 0));
            assertEquals(deck.y, surface.max(Direction.Axis.Y), 1e-8);
            assertEquals(deck.y - 2.25, surface.min(Direction.Axis.Y), 1e-8);
            assertTrue(MillenniumCollision.supportsBoat(List.of(site), START + tick, boat));
        }
        for (double dy : new double[]{.001, -.001, .1}) {
            assertFalse(MillenniumCollision.supportsBoat(List.of(site), START + 15, body.move(0, dy, 0)));
        }
        assertFalse(MillenniumCollision.supportsBoat(List.of(site), START + 30, body));
        assertTrue(MillenniumCollision.supportsBoat(List.of(site), START + 45, body));
    }

    @Test
    void aClosingGapLiftsOrLowersAnEntityWithoutDrivingItIntoTheFixedSocket() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(HOST, front, START);
            double angle = Math.toRadians(site.heading() - 12.5);
            for (double y : new double[]{0, -.05, .05}) {
                var middle = site.center().add(136 * Math.cos(angle), y, -136 * Math.sin(angle));
                var body = AABB.ofSize(middle, .9, .9, .9);
                assertTrue(MillenniumCollision.shape(site, START + 29, body).isEmpty());
                for (int tick = 30; tick <= 40; tick++) {
                    var motion = MillenniumCollision.sweep(site, START + tick, body);
                    if (motion != null) {
                        assertTrue(motion.offset().length() <= .650001);
                        assertEquals(0., motion.offset().horizontalDistance(), .00001);
                        body = body.move(motion.offset());
                    }
                    if (tick >= 34) {
                        assertTrue(MillenniumCollision.shape(site, START + tick, body).isEmpty());
                        assertTrue(Math.abs(body.getCenter().y - site.center().y) >= 1.575);
                    }
                }
            }
        }
    }

    private static boolean occupied(MillenniumWorld.Installation site, int tick, Vec3 point) {
        return !MillenniumCollision.shape(site, START + tick, AABB.ofSize(point, .04, .04, .04)).isEmpty();
    }
}
