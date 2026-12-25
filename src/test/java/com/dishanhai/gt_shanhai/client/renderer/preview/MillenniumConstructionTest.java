package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumConstructionTest {
    private static final int Y = 120;
    private static MillenniumWorld.Installation site(MillenniumWork work) {
        return new MillenniumWorld.Installation(new BlockPos(MillenniumGeometry.CONTROLLER_OFFSET, Y, 0),
                Direction.EAST, 0, work);
    }

    private static MillenniumWork order(int target, int tick, String state) {
        int duration = switch (target) {
            case 5 -> 80;
            case 6 -> 100;
            default -> 60;
        };
        boolean shortfall = state.equals("material");
        return new MillenniumWork(target - 1, target, target == 6 ? "x" : "g1", tick, duration, state, 8,
                shortfall ? "gt_shanhai:millennium_armor" : "", shortfall ? 1 : 0, "off");
    }

    @AfterEach
    void clear() {
        MillenniumConstruction.reset();
    }

    @Test
    void worldUsesPaidBlocksUntilCertificationWhileTerminalRetainsAssemblyAnimation() {
        for (int grade = 1; grade < 4; grade++) {
            for (var state : List.of("running", "material", "blocked", "offline", "paused")) {
                var frame = MillenniumConstruction.sample(site(order(grade + 1, 31, state)), 200, false, false);
                assertTrue(frame.front() > .5f);
                assertEquals(grade, MillenniumRenderer.meshIndex(frame.panelGrade(false), 0));
                assertEquals(grade + 1, MillenniumRenderer.meshIndex(frame.panelGrade(true), 0));
            }
            var certified = MillenniumConstruction.sample(site(MillenniumWork.idle(grade + 1, "off")), 201, false, false);
            assertEquals(grade + 1, certified.panelGrade(false));
        }
        for (int target : List.of(5, 6)) {
            var ring = MillenniumConstruction.sample(site(order(target, 40, "running")), 220, false, false);
            assertTrue(ring.visible(target));
            assertEquals(4, MillenniumRenderer.meshIndex(ring.panelGrade(false), 0));
        }
    }

    @Test
    void surveyAndLaunchDoNotCreateUnbuiltSurfaces() {
        for (int grade = 1; grade <= 6; grade++) {
            var frame = MillenniumConstruction.sample(site(MillenniumWork.idle(grade, "off")), 123, false, false);
            for (int i = 1; i <= 6; i++) assertEquals(i <= grade, frame.visible(i));
            assertEquals(0, frame.field());
            if (grade == 6) break;
            int target = grade + 1;
            var start = MillenniumConstruction.sample(site(order(target, 0, "running")), 50, false, false);
            assertFalse(start.visible(target));
            assertEquals(0f, start.front());
            assertEquals(0f, start.flight());
            int duration = start.work().duration();
            var mid = MillenniumConstruction.sample(site(order(target, duration / 2, "running")), 500, false, false);
            assertTrue(mid.visible(target));
            assertEquals(grade, mid.work().grade());
            assertEquals(.5f, mid.front(), 1e-5f);
            assertEquals(1f, mid.field(), 1e-5f);
            assertFalse(mid.visible(target + 1));
            var finish = MillenniumConstruction.sample(site(order(target, duration - 1, "running")), 600, false, false);
            assertEquals(1f, finish.front());
            assertEquals(0f, finish.field());
            assertEquals(grade, finish.work().grade());
        }
    }

    @Test
    void stopLocksOnlyTheNewPoseAndRecallsAllCraftEvenWhenPacketsAreRepeated() {
        for (String state : List.of("paused", "material", "offline", "blocked")) {
            var running = site(order(3, 30, "running"));
            var paused = site(order(3, 30, state));
            MillenniumConstruction.reset();
            var busy = MillenniumConstruction.sample(running, 125, false, false);
            var stop = MillenniumConstruction.sample(paused, 126, false, false);
            assertEquals(busy.flight(), stop.flight());
            assertEquals(0, stop.field());
            var halfway = MillenniumConstruction.sample(paused, 132.4, false, false);
            assertEquals(.5f, halfway.flight(), 1e-5f);
            var held = MillenniumConstruction.sample(paused, 301, false, false);
            assertEquals(0, held.flight());
            assertEquals(stop.front(), held.front());
            assertEquals(126, held.tick(3, 301));
            assertEquals(301, held.tick(2, 301));
            var restart = MillenniumConstruction.sample(running, 302, false, false);
            assertEquals(0, restart.flight());
            assertEquals(1, MillenniumConstruction.sample(running, 310, false, false).field(), 1e-5);
            var reduced = MillenniumConstruction.sample(running, 310, true, true);
            assertEquals(0, reduced.field());
            assertEquals(busy.front(), reduced.front());
        }
    }

    @Test
    void mismatchedMenuAndWorldGradesNeverExposeAProvisionalLayerAsComplete() {
        var active = site(order(6, 99, "running"));
        var optics = MillenniumOptics.INSTANCE;
        assertSame(active, optics.matching(active, 0));
        assertSame(active, optics.matching(active, 5));
        assertNull(optics.matching(active, 6));
        assertNull(optics.matching(active, 4));
        assertNull(optics.matching(null, 5));
        var committed = site(MillenniumWork.idle(6, "s"));
        assertSame(committed, optics.matching(committed, 6));
        assertNull(optics.matching(committed, 5));
    }

    @Test
    void openingDuringARecallPreservesTheLockedPlateAndDoesNotSeekTheWorldClock() {
        var busy = site(order(3, 30, "running"));
        var paused = site(order(3, 30, "paused"));
        MillenniumConstruction.sample(busy, 123, false, false);
        MillenniumConstruction.sample(paused, 125, false, false);
        var live = MillenniumConstruction.sample(paused, 131.4, false, false);
        assertEquals(125, live.pose());
        assertEquals(.5f, live.flight(), .00001f);
        assertEquals(live, MillenniumConstruction.sample(paused, 131.4, false, true));
        MillenniumConstruction.sample(busy, 10, true, true);
        assertEquals(live, MillenniumConstruction.sample(paused, 131.4, false, false));
        var other = new MillenniumWorld.Installation(paused.controller(), paused.front(), 222, paused.work());
        assertEquals(701, MillenniumConstruction.sample(other, 701, false, true).pose());
    }

    @Test
    void orbitSkinsReuseAllContactTrianglesAndStayWithinTheirWorldEnvelope() {
        for (int ring = 0; ring < 2; ring++) {
            int index = ring;
            var reference = new java.util.ArrayList<Vector3f>();
            MillenniumOrbit.belt(ring).forEach(piece -> MillenniumMesh.emitRing(
                    (x, y, z, u, v, layer, face, seed, edge, color) -> reference.add(new Vector3f((float) x, (float) y, (float) z)), piece));
            int[] count = {0};
            MillenniumOrbitMesh.emit((x, y, z, u, v, layer, face, seed, edge, color) -> {
                assertEquals(13 + index, layer);
                var point = new Vector3f((float) x, (float) y, (float) z);
                assertTrue(point.isFinite() && point.length() < MillenniumOrbit.REACH);
                if (face < 4) assertEquals(reference.get(count[0]++), point);
            }, ring);
            assertEquals(MillenniumOrbit.SEGMENTS * 48, count[0]);
            assertEquals(reference.size(), count[0]);
        }
    }

    @Test
    void allTwelveDronesChangeHullAtEachGradeAndCarryNoRays() {
        var shapes = new HashSet<Integer>();
        for (int grade = 1; grade <= 6; grade++) {
            int[] counts = new int[12];
            MillenniumFleet.emit((x, y, z, u, v, layer, face, seed, edge, color) -> {
                assertEquals(10, layer);
                assertTrue(x*x + y*y + z*z < 25);
                assertNotEquals(MillenniumFixtures.Paint.RAY.ordinal(), face);
                counts[seed]++;
            }, grade, true);
            assertTrue(Arrays.stream(counts).allMatch(n -> n > 0 && n == counts[0] && n % 3 == 0));
            assertTrue(shapes.add(counts[0]));
        }
        int[] lanes = new int[12], chips = new int[12];
        MillenniumField.emit((x, y, z, u, v, layer, face, seed, edge, color) -> {
            if (layer == 15) lanes[seed] |= 1 << face;
            else if (layer == 16) chips[seed] |= 1 << face;
            else fail("Unknown field surface " + layer);
        });
        assertTrue(Arrays.stream(lanes).allMatch(bits -> bits == 0x7f));
        assertTrue(Arrays.stream(chips).allMatch(bits -> bits == 0xff));
    }

    @Test
    void precipitationIgnoresProvisionalBeltsAndFollowsTheRealTilt() {
        var rain = new MillenniumRainOcclusion();
        var position = MillenniumOrbit.orientation(1, 0).transform(new Vector3f(0, 0, MillenniumOrbit.radius(1)));
        int z = Math.round(position.z);
        assertTrue(z > 150);
        rain.prepare(List.of(site(order(6, 99, "running"))), 0, 0, Y + position.y, z);
        assertEquals(Y, rain.clip(0, z, Y, Y + 80));
        rain.prepare(List.of(site(MillenniumWork.idle(6, "g"))), 0, 0, Y + position.y, z);
        assertTrue(rain.clip(0, z, Y, Y + 80) > Y + position.y);
        rain.prepare(List.of(site(order(5, 79, "paused"))), 15, -135, Y, 0);
        assertEquals(110, rain.clip(-135, 0, 110, 130));
        rain.prepare(List.of(site(MillenniumWork.idle(5, "off"))), 15, -135, Y, 0);
        assertEquals(122, rain.clip(-135, 0, 110, 130));
    }
}
