package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;

import static com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftOptics.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftOpticsTest {
    @ParameterizedTest
    @CsvSource({"STANDARD,68", "AB,84", "O,101"})
    void coronaFollowsTheMeasuredShellDiameter(Tier tier, int diameter) {
        assertEquals(diameter, HelioliftOptics.diameter(HelioliftLayout.of(tier)));
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void reflectedLightIsConfinedToTheTwoCollarsOfEachActiveBeam(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var lenses = new HashSet<BlockPos>();
        for (int i = 0; i < layout.size(); i++) {
            if (layout.material(i).equals("flare")) lenses.add(new BlockPos(layout.x(i), layout.y(i), layout.z(i)));
        }
        var seen = new HashSet<BlockPos>();
        for (var mirror : HelioliftLightMesh.reflectors(layout)) {
            assertTrue(seen.add(mirror.cell()));
            assertTrue(lenses.contains(mirror.cell()));
            var beam = layout.beams().get(mirror.channel());
            var cell = Vec3.atLowerCornerOf(mirror.cell());
            var direction = beam.end().subtract(beam.start()).normalize();
            boolean source = mirror.axis().dot(direction) > 0;
            assertEquals(1., Math.abs(mirror.axis().dot(direction)), 1.e-6);
            assertTrue(cell.distanceTo(source ? beam.start() : beam.end()) <= 3.);
            int bit = 1 << mirror.channel();
            assertTrue(mirror.active(bit));
            assertFalse(mirror.active(~bit));
        }
        assertFalse(seen.contains(layout.anchor()));
        for (var beam : layout.beams()) {
            assertTrue(seen.contains(beam.source()));
            assertTrue(seen.contains(beam.sink()));
        }
    }

    @Test
    void coronaCapAndOuterGlowShareEveryBoundaryIncludingTheLastMeridian() {
        var format = DefaultVertexFormat.POSITION_COLOR_TEX;
        var mesh = new BufferBuilder(12 * 1024);
        mesh.begin(VertexFormat.Mode.QUADS, format);
        HelioliftLightMesh.corona(mesh, 101, 197);
        var data = mesh.end();
        try {
            var vertices = data.vertexBuffer().order(ByteOrder.nativeOrder());
            int stride = format.getVertexSize();
            int sectors = 48, bands = 13;
            assertEquals(sectors * bands * 4, data.drawState().vertexCount());
            for (int sector = 0; sector < sectors; sector++) {
                for (int band = 0; band < bands; band++) {
                    int pos = (sector * bands + band) * 4 * stride;
                    int next = (((sector + 1) % sectors) * bands + band) * 4 * stride;
                    assertEquals(CORONA, vertices.get(pos + 12));
                    assertEquals(101, vertices.get(pos + 13));
                    assertEquals(197, Byte.toUnsignedInt(vertices.get(pos + 14)));
                    // A packed UV pair is compared bit for bit, including the wrap at 2 pi.
                    assertEquals(vertices.getLong(pos + 3 * stride + 16), vertices.getLong(next + 16));
                    assertEquals(vertices.getLong(pos + 2 * stride + 16), vertices.getLong(next + stride + 16));
                    if (band == 0) assertEquals(0f, vertices.getFloat(pos + 16));
                    if (band == bands - 1) {
                        assertEquals(1f, vertices.getFloat(pos + 16));
                        assertEquals(2f, vertices.getFloat(pos + stride + 16));
                    } else {
                        assertEquals(vertices.getLong(pos + stride + 16), vertices.getLong(pos + 4 * stride + 16));
                    }
                }
            }
        } finally {
            data.release();
        }
    }

    @ParameterizedTest
    @CsvSource({"STANDARD, 12, 54", "AB, 16, 132", "O, 16, 172"})
    void eachPortAndPathCellControlsOnlyItsOwnChannel(Tier tier, int ports, int air) {
        var layout = HelioliftLayout.of(tier);
        var lenses = new HashSet<BlockPos>();
        var clear = new HashSet<BlockPos>();
        for (var beam : layout.beams()) {
            lenses.add(beam.source());
            lenses.add(beam.sink());
            clear.addAll(beam.path());
        }
        assertEquals(ports, lenses.size());
        assertEquals(air, clear.size());
        int full = (1 << layout.beams().size()) - 1;
        IntSupplier active = () -> channels(layout, lenses::contains, clear::contains);
        assertEquals(full, active.getAsInt());
        for (int i = 0; i < layout.beams().size(); i++) {
            var beam = layout.beams().get(i);
            interrupt(lenses, beam.source(), active, full, i);
            interrupt(lenses, beam.sink(), active, full, i);
            for (var pos : beam.path()) interrupt(clear, pos, active, full, i);
        }
    }

    private static void interrupt(Set<BlockPos> available, BlockPos pos, IntSupplier active, int full, int index) {
        assertTrue(available.remove(pos));
        assertEquals(full ^ (1 << index), active.getAsInt(), pos::toString);
        available.add(pos);
        assertEquals(full, active.getAsInt(), pos::toString);
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void overlappingFaultsRecoverIndependentlyWithoutRenumbering(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var beams = layout.beams();
        int last = 1 << (beams.size() - 1);
        int full = (1 << beams.size()) - 1;
        var missing = new HashSet<>(List.of(beams.getFirst().source(), beams.get(1).sink()));
        var blocked = new HashSet<>(List.of(beams.getFirst().path().getFirst(), beams.getLast().path().getLast()));
        IntSupplier active = () -> channels(layout, p -> !missing.contains(p), p -> !blocked.contains(p));
        assertEquals(full & ~(3 | last), active.getAsInt());
        missing.remove(beams.getFirst().source());
        assertEquals(full & ~(3 | last), active.getAsInt());
        missing.clear();
        assertEquals(full & ~(1 | last), active.getAsInt());
        blocked.remove(beams.getFirst().path().getFirst());
        assertEquals(full & ~last, active.getAsInt());
        blocked.clear();
        assertEquals(full, active.getAsInt());
        assertEquals(0, channels(layout, p -> false, p -> true));
        assertEquals(0, channels(layout, p -> true, p -> false));
    }

    @Test
    void shaderRoleNumbersAndMaterialsStayInSync() {
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8},
                new int[]{BEAM, CONTACT, GRID, NODE, RAIL, RED, PORT, CORONA, REFLECTION});
        for (var key : List.of("amber", "ice", "violet")) assertEquals(GRID, role(key), key);
        assertEquals(NODE, role("node"));
        assertEquals(RAIL, role("circuit"));
        assertEquals(RED, role("red"));
        assertEquals(PORT, role("port"));
        for (var key : List.of("frame", "armor", "nickel", "fins", "claret", "night", "indigo",
                "rim", "graphite", "alloy", "flare", "jet", "plasma", "unknown")) assertEquals(-1, role(key), key);
    }

    @Test
    void onlyBrightOverworldSkiesAttenuateBehindThePlasma() {
        assertEquals(0f, daylight(false, 1f));
        assertEquals(0f, daylight(true, 0f));
        assertEquals(0f, daylight(true, .2f));
        assertEquals(.5f, daylight(true, .6f), 1.e-6f);
        assertEquals(1f, daylight(true, 1f));
        assertEquals(1f, daylight(true, 1.1f));
    }

    @Test
    void phaseInterpolatesAndWrapsOrFreezesWithReducedMotion() {
        assertEquals(0f, phase(360, 0, false));
        assertEquals(Math.PI / 2, phase(90, 0, false), 1e-6);
        assertEquals(90.5 * Math.TAU / 360, phase(90, .5f, false), 1e-6);
        assertEquals(Math.TAU, phase(359, 1, false), 1e-6);
        assertEquals(phase(359, .75f, false), phase(-1, .75f, false));
        assertEquals(phase(90, .5f, false), phase((1L << 42) * 360 + 90, .5f, false));
        assertEquals(0f, phase(90, .5f, true));
        assertEquals(0f, phase(Long.MAX_VALUE, .75f, true));
    }
}
