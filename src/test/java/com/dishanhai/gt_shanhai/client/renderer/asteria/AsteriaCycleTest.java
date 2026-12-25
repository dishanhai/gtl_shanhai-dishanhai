package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaRotation;
import com.dishanhai.gt_shanhai.network.AsteriaSyncPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaCycleTest {
    @Test void settledBayStaysEmptyUntilNextPaidBatchAndSeatsOnlyThatOre() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(58,58,60,true,-1), 58);
        cycle.update(packet(59,59,60,true,-1), 59);
        cycle.update(packet(60,0,0,false,60), 60);
        for (double now : new double[]{60,60.25,61,65,120}) {
            var gap = cycle.frame(now,false);
            assertEquals(0f, gap.intake());
            assertEquals(65535, gap.cut());
            assertEquals(0f, gap.laser());
            assertEquals(60f, gap.clock());
            assertEquals(AsteriaRotation.yaw(60), gap.yaw());
        }
        cycle.update(packet(61,1,60,true,60), 121);
        assertEquals(0f, cycle.frame(121,false).intake());
        var middle = cycle.frame(124,false);
        assertEquals(.5f, middle.intake(), 1e-5);
        assertEquals(0f, middle.laser());
        assertEquals(61f, middle.clock());
        assertEquals(1f, cycle.frame(127,false).intake());
        assertEquals(1f, cycle.frame(121,true).intake());

        // Pausing or resuming the same paid job is not an incoming asteroid.
        cycle.update(packet(61,1,60,false,60), 140);
        assertEquals(1f, cycle.frame(140,false).intake());
        assertEquals(0f, cycle.frame(140,false).laser());
        cycle.update(packet(62,2,60,true,60), 143);
        assertEquals(1f, cycle.frame(143,false).intake());
    }

    @Test void directBatchRolloverKeepsPaidRingMotionAndDoesNotRewindExcavationThroughAnOldJob() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(59,59,60,true,10), 59);
        cycle.update(packet(61,1,60,true,60), 61);
        var first = cycle.frame(61,false);
        assertEquals(AsteriaRotation.yaw(59), first.yaw());
        assertEquals(1 / 60f, first.phase());
        assertEquals(0f, first.intake());
        cycle.update(packet(62,2,60,true,60), 62);
        assertTrue(cycle.frame(62,false).intake() > 0);
        assertEquals(1f, cycle.frame(70,false).intake());
    }

    @Test void loadingPreviewHasNoWorldClockOrServerSample() {
        var start = AsteriaCycle.loadingFrame(0, false);
        var next = AsteriaCycle.loadingFrame(6, false);
        assertEquals(1, start.laser());
        assertEquals(1, start.flow(1));
        assertTrue(next.cut() > start.cut());
        assertTrue(next.yaw() > 0 && next.orbit() < 0);
        assertEquals(start.cut(), AsteriaCycle.loadingFrame(24, false).cut());
        assertEquals(AsteriaCycle.loadingFrame(0, true), AsteriaCycle.loadingFrame(300, true));
    }

    private static AsteriaSyncPacket packet(long ticks, int progress, int duration, boolean working, long receipt) {
        return new AsteriaSyncPacket(new ResourceLocation("minecraft:overworld"), BlockPos.ZERO, Direction.SOUTH,
                ticks, progress, duration, working, receipt);
    }

    private static DataInputStream read(String file) throws IOException {
        return new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(
                Path.of("src/main/resources/assets/gt_shanhai/asteria", file + ".bin.gz")))));
    }

    @Test
    void progressCannotDriftAndPendingMatterDrainsInOrder() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(0,0,0,false,-1),0);
        assertEquals(0, cycle.frame(30,false).cut());
        cycle.update(packet(92,92,320,true,-1),40);
        cycle.update(packet(96,96,320,true,-1),44);
        assertEquals(AsteriaRotation.yaw(94), cycle.frame(46,false).yaw());
        assertEquals(94 / 320f, cycle.frame(46,false).phase());
        var active = cycle.frame(48,false);
        assertEquals(.30f, active.phase(), 1e-5);
        assertEquals(1, active.laser());
        assertTrue(active.gate() > .9f);
        assertEquals(1, active.flow(.5f));
        assertEquals(active.cut(), cycle.frame(500,false).cut());
        assertEquals(0, cycle.frame(500,false).laser());
        cycle.update(packet(96,96,320,false,-1),49);
        var stopping = cycle.frame(61,false);
        assertEquals(0, stopping.laser());
        assertEquals(0, stopping.flow(.15f));
        assertEquals(1, stopping.flow(.9f));
        assertEquals(0, cycle.frame(100,false).gate());
        assertEquals(active.yaw(), cycle.frame(100,false).yaw());
        assertEquals(active.cut(), cycle.frame(100,false).cut());
        cycle.update(packet(97,97,320,true,-1),101);
        assertTrue(cycle.frame(102,false).cut() > active.cut());
        cycle.update(packet(320,320,320,false,-1),350);
        assertEquals(65535, cycle.frame(352,false).cut());
        cycle.update(packet(320,0,0,false,360),360);
        assertEquals(65535, cycle.frame(400,false).cut());
        cycle.update(packet(322,2,480,true,360),401);
        assertEquals(0, cycle.frame(401,false).cut());
        assertEquals(AsteriaRotation.orbit(322), cycle.frame(401,true).orbit());
    }

    @Test void earlyPacketsDoNotJumpAcrossUnfinishedMotionOrPredictUnpaidWork() {
        var cycle = new AsteriaCycle();
        for (int i = 0; i < 200; i++) {
            double now = i + (i % 2 == 0 ? 0 : .30);
            var before = i == 0 ? null : cycle.frame(now, false);
            cycle.update(packet(57500 + i, i, 320, true, 1), now);
            var after = cycle.frame(now, false);
            if (before != null) {
                assertEquals(before.yaw(), after.yaw(), 1e-6);
                assertEquals(before.orbit(), after.orbit(), 1e-6);
                assertEquals(before.phase(), after.phase(), 1e-6);
            }
            assertTrue(after.phase() <= i / 320f);
            assertEquals(after.yaw(), cycle.frame(now, true).yaw());
            if (i >= 2 && i % 2 == 0) {
                assertEquals((i - .2) / 320, cycle.frame(now + 1.1, false).phase(), 1e-6);
            }
        }
        var stopped = cycle.frame(230, false);
        assertEquals(199 / 320f, stopped.phase());
        assertEquals(AsteriaRotation.yaw(57699), stopped.yaw());
        assertEquals(0, stopped.laser());
    }

    @Test void largeWorkCountersRetainTheSamePoseAsTheCollisionGrid() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(Long.MAX_VALUE - 1, 18, 320, true, 1), 0);
        cycle.update(packet(Long.MAX_VALUE, 19, 320, true, 1), 1);
        var frame = cycle.frame(2, false);
        assertEquals(AsteriaRotation.yaw(Long.MAX_VALUE % 3600), frame.yaw());
        assertEquals(AsteriaRotation.orbit(Long.MAX_VALUE % 1440), frame.orbit());
    }

    @Test void extremeLoadBrightensExistingHeadsWithoutMovingOrAddingAny() throws IOException {
        var cycle = new AsteriaCycle();
        cycle.update(packet(184,184,320,true,-1),32);
        var idleLoad = cycle.frame(32, false);
        var peak = StellarLoad.mining(Long.MAX_VALUE, Long.MAX_VALUE, 0);
        var boosted = cycle.frame(32, false, peak);
        assertEquals(idleLoad, AsteriaCycle.previewFrame(184 / 320f,184,true,false));
        assertEquals(idleLoad.cut(), boosted.cut());
        assertEquals(idleLoad.gate(), boosted.gate());
        assertEquals(idleLoad.yaw(), boosted.yaw());
        assertEquals(idleLoad.orbit(), boosted.orbit());
        assertTrue(boosted.emission() > idleLoad.emission() && boosted.emission() < 3);
        assertTrue(boosted.reception() > cycle.frame(40, false, peak).reception());
        assertEquals(cycle.frame(32, true, peak).reception(), cycle.frame(40, true, peak).reception());
        assertEquals(0, cycle.frame(32, false, StellarLoad.mining(Long.MAX_VALUE, 0, 0)).reception());
        try (var input = read("depletion")) {
            var body = AsteriaBody.read(input);
            var base = new AsteriaBeams(body, idleLoad);
            var loaded = new AsteriaBeams(body, boosted);
            assertEquals(8, loaded.beams.length);
            int hits = 0;
            for (int i = 0; i < loaded.beams.length; i++) {
                var a = base.beams[i];
                var b = loaded.beams[i];
                if (a == null) {
                    assertNull(b);
                    continue;
                }
                assertEquals(a.source(), b.source());
                assertEquals(a.hit().point(), b.hit().point());
                assertTrue(b.weight() > a.weight());
                hits++;
            }
            assertTrue(hits >= 4);
        }
    }

    @Test void deliveryAndLastPaidTickIlluminateRetractedLensesWithoutReopeningTheMine() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(320,0,0,false,320),320);
        var settled = cycle.frame(320, false, StellarLoad.mining(1, 64, Long.MAX_VALUE));
        assertTrue(settled.reception() > 0 && settled.delivery() > 0);
        assertTrue(settled.emission() > cycle.frame(320, false, StellarLoad.mining(1, 64, 0)).emission());
        assertEquals(0, settled.laser());
        assertEquals(0, settled.gate());
        assertEquals(0, settled.flow(.5f));
        assertEquals(65535, settled.cut());
        assertEquals(0, cycle.frame(321, false, StellarLoad.NONE).emission());
        assertEquals(0, AsteriaCycle.loadingFrame(1, false).reception());
    }

    @Test void consecutiveWorldSamplesUseTheSamePoseAcrossOrbitWrapAndReducedMotion() {
        var cycle = new AsteriaCycle();
        cycle.update(packet(1439, 19, 320, true, 1), 29);
        cycle.update(packet(1440, 20, 320, true, 1), 30);
        for (double dt : new double[]{0, .25, .5, .99, 1, 3.25}) {
            double ticks = 1439 + Math.min(1, dt);
            var frame = cycle.frame(30 + dt, false);
            var reduced = cycle.frame(30 + dt, true);
            assertEquals(AsteriaRotation.orbit(ticks), frame.orbit());
            assertEquals(AsteriaRotation.yaw(ticks), frame.yaw());
            assertEquals(frame.orbit(), reduced.orbit());
            assertEquals(frame.yaw(), reduced.yaw());
            assertEquals(0, reduced.clock());
        }
    }

    @Test
    void packetPreservesLargeCountersAndRejectsMalformedWork() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var sample = packet(1L<<34, 157, 320, true, 1L<<33);
            sample.encode(buf);
            assertEquals(sample, new AsteriaSyncPacket(buf));
            assertEquals(0, buf.readableBytes());
            assertThrows(IllegalArgumentException.class, () -> packet(2, -1, 25, false, -1));
            assertThrows(IllegalArgumentException.class, () -> packet(2, 26, 25, false, -1));
            assertThrows(IllegalArgumentException.class, () -> packet(2, 25, 25, true, -1));
        } finally {
            buf.release();
        }
    }

    @Test
    void ringsAndAllExcavationFacesUseTheSameU16Timeline() throws IOException {
        for (var part : AsteriaAssets.Part.values()) try (var input = read(part.name)) {
            var words = AsteriaAssets.readFaces(input);
            // The separate V3 window pass has 248 faces. Check each part against its source geometry.
            int faces = switch (part) {
                case EQUATOR -> 311694;
                case OBLIQUE -> 231216;
                case CAPTURE -> 1168;
                case ASTEROID -> 261703;
                case GLASS -> 5175;
                case BRIDGE -> 11020;
                case WINDOWS -> 248;
            };
            assertEquals(4 * faces, words.length, part.name);
            int previous = 0, initial = 0, revealed = 0;
            for (int i = 3; i < words.length; i += 4) {
                int start = words[i] >>> 16;
                if (part == AsteriaAssets.Part.ASTEROID) {
                    if (start < previous) fail("Unsorted excavation face");
                    previous = start;
                    if (start == 0) initial++;
                    if (start > 0 && start <= 32767 && (words[i] & 65535) > 32767) revealed++;
                } else if (words[i] != 65535) fail("Ring face must be permanent");
            }
            if (part == AsteriaAssets.Part.ASTEROID) {
                assertEquals(22594, initial);
                assertTrue(revealed > 5000);
            }
        }
    }

    @Test
    void glowDrawsOnlyEmittersAndKeepsEachFaceIntact() throws IOException {
        for (var part : AsteriaAssets.Part.values()) {
            if (part == AsteriaAssets.Part.ASTEROID) continue;
            try (var input = read(part.name)) {
                int[] words = AsteriaAssets.readFaces(input);
                int[] source = words.clone();
                int count = AsteriaAssets.groupEmitters(words, words.length / 4);
                int expected = switch (part) {
                    case BRIDGE -> 523;
                    case CAPTURE -> 80;
                    case EQUATOR -> 3935;
                    case OBLIQUE -> 12824;
                    default -> 0;
                };
                assertEquals(expected, count, part.name);
                int next = 0;
                for (int i = 0; i < source.length; i += 4) {
                    switch (source[i + 1] & 255) {
                        case 2, 10, 15, 18, 30 -> {
                            for (int k = 0; k < 4; k++) assertEquals(source[i+k], words[next++]);
                        }
                    }
                }
                assertEquals(4 * count, next);
            }
        }
    }

    @Test
    void worldBridgeLeavesThePanelVisibleAndStandaloneViewsKeepAllItsFaces() throws IOException {
        try (var input = read("bridge")) {
            int[] words = AsteriaAssets.readFaces(input);
            int count = AsteriaAssets.groupBridgeShell(words);
            assertEquals(10932, count);
            assertEquals(523, AsteriaAssets.groupEmitters(words, count));
            var fronts = new java.util.HashSet<BlockPos>();
            for (int i = 0; i < words.length; i += 4) {
                int x = words[i] >> 16, y = (short) words[i], z = words[i + 1] >> 16;
                boolean panel = AsteriaLayout.isPanelCell(x, y, z);
                assertEquals(i >= count * 4, panel);
                if (panel) {
                    assertEquals(x == 0 && y == -11 ? 14 : 19, words[i + 1] & 255, "helm or plating");
                    if ((words[i + 1] >> 8 & 255) == 0) assertTrue(fronts.add(new BlockPos(x,y,z)));
                }
            }
            assertEquals(27, fronts.size());
        }
        try (var input = read("windows")) {
            int[] words = AsteriaAssets.readFaces(input);
            assertEquals(words.length / 4, AsteriaAssets.groupBridgeShell(words));
        }
    }

    @Test
    void cutterTrackingDoesNotSnapAcrossSeamsOnTheDefaultJob() throws IOException {
        AsteriaBody body;
        try (var input = read("depletion")) {
            body = AsteriaBody.read(input);
        }
        var previous = new Vector3f[8];
        int samples = 0, jumps = 0, veins = 0;
        // Three 320-tick batches, sampled at 80 FPS, including different ring phases.
        for (int i = 0; i < 3 * 320 * 4; i++) {
            var frame = AsteriaCycle.previewFrame(i % 1280 / 1280f, i * .25, true, false);
            var rig = new AsteriaBeams(body, frame);
            for (int j = 0; j < previous.length; j++) {
                var beam = rig.beams[j];
                if (beam == null) {
                    previous[j] = null;
                    continue;
                }
                var hit = beam.hit();
                if (hit.vein()) veins++;
                if (previous[j] != null && previous[j].distanceSquared(hit.point()) > 16) jumps++;
                previous[j] = hit.point();
                samples++;
            }
        }
        // Occasional depth discontinuities are necessary as the front voxel disappears.
        assertTrue(samples > 18000);
        assertTrue(jumps < samples / 100, "More than 1% of hits jumped over four blocks: " + jumps);
        assertTrue(veins > samples / 6, "Too few cutters reached exposed veins: " + veins);
    }

    @Test
    void cuttersStayOnSurvivingFaceAtEveryWorkingTickAndThroughFullRotation() throws IOException {
        AsteriaBody body;
        try (var input = read("depletion")) {
            body = AsteriaBody.read(input);
        }
        var cycle = new AsteriaCycle();
        for (int tick = 0; tick < 1440; tick++) {
            cycle.update(packet(tick, tick%480, 480, true, tick/480), tick);
            var frame = cycle.frame(tick+1,false);
            if (frame.laser() <= 0) continue;
            var rig = new AsteriaBeams(body,frame);
            int count = 0;
            for (var beam : rig.beams) if (beam != null) {
                var hit = beam.hit();
                assertNotNull(hit);
                assertTrue(hit.end() > frame.cut());
                Vector3f p = hit.point();
                var first = body.first(beam.source(),p.x,p.y,p.z,frame.cut());
                assertNotNull(first);
                assertTrue(first.point().distance(p) < .01);
                count++;
            }
            assertTrue(count >= 4);
            for (int i = 0; i < 2; i++) assertNotNull(rig.aim(body, rig.intakes[i], i));
        }
        assertNull(body.first(new Vector3f(100,0,0),0,0,0,65535));
        assertNotNull(body.first(new Vector3f(100,0,0),0,0,0,65534));
    }
}
