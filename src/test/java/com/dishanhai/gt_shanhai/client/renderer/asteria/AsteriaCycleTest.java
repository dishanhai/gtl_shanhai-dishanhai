package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout;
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
        assertEquals(0, cycle.frame(401,true).orbit());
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
