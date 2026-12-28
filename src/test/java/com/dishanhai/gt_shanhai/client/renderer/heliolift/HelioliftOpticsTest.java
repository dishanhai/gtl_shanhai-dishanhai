package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

import static com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftDockMesh.*;
import static com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftOptics.firstIssue;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftOpticsTest {
    @ParameterizedTest
    @EnumSource(Tier.class)
    void visibleStarSurvivesAnOffscreenLowerPole(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var center = new BlockPos(42, 133, -39);
        var eye = new Vec3(107.5, 142.62, -27.5);
        var pose = new Matrix4f().lookAt(0, 0, 0, -65, -9.12f, -11, 0, 1, 0);
        var projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9, .05f, 1024);
        var frustum = new Frustum(pose, projection);
        frustum.prepare(eye.x, eye.y, eye.z);
        var pole = new AABB(center.offset(layout.anchor()));
        assertFalse(frustum.isVisible(pole));
        var shell = new AABB(center).inflate(Math.max(layout.buildWidth(), layout.buildDepth()) * .5 + 10);
        assertTrue(HelioliftRenderer.visible(shell, frustum));
        assertFalse(HelioliftRenderer.visible(shell.move(240, 0, 0), frustum));
        assertTrue(HelioliftRenderer.visible(shell.move(-650, 0, 0), frustum));
        assertFalse(HelioliftRenderer.visible(shell.move(-1300, 0, 0), frustum));
    }

    @ParameterizedTest
    @MethodSource("layouts")
    void flyingAboveWatchedChunksDoesNotSwitchBackToBlocks(HelioliftLayout layout) {
        var shell = new AABB(new BlockPos(42, 120, -39))
                .inflate(Math.max(layout.buildWidth(), layout.buildDepth()) * .5 + 10);
        var pose = new Matrix4f().lookAt(0, 0, 0, 0, -1, 0, 0, 0, -1);
        var projection = new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9, .05f, 1024);
        var frustum = new Frustum(pose, projection);
        for (int gap : new int[]{511, 512, 513, 640, 1200}) {
            var eye = shell.getCenter().add(0, shell.getYsize() / 2 + gap, 0);
            frustum.prepare(eye.x, eye.y, eye.z);
            assertEquals(gap < 1024, HelioliftRenderer.visible(shell, frustum), "gap=" + gap);
        }
    }

    static List<HelioliftLayout> layouts() {
        return List.of(HelioliftLayout.of(Tier.STANDARD), HelioliftLayout.of(Tier.AB), HelioliftLayout.of(Tier.O),
                HelioliftLayout.unified(), HelioliftLayout.expanded());
    }

    @ParameterizedTest
    @MethodSource("layouts")
    void serviceFacesTrackRealHatchesAndLeaveTheLandingClear(HelioliftLayout layout) {
        var ports = new ArrayList<BlockPos>();
        for (int i = layout.size(); i < layout.buildSize(); i++) {
            if (layout.hatch(i)) ports.add(new BlockPos(layout.x(i), layout.y(i), layout.z(i)));
        }
        boolean bays = layout == HelioliftLayout.expanded();
        assertEquals(bays ? 34 : 10, ports.size());
        int[] front = new int[PORT + ports.size()], top = new int[front.length];
        var format = DefaultVertexFormat.POSITION_COLOR_TEX;
        var staging = new BufferBuilder(1 << 18);
        staging.begin(VertexFormat.Mode.QUADS, format);
        try (var dock = new HelioliftDockMesh(layout)) {
            dock.write(staging);
        }
        var data = staging.end();
        int controller = layout.controller().getX();
        boolean west = false, northBay = false, southBay = false;
        try {
            var vertices = data.vertexBuffer().order(ByteOrder.nativeOrder());
            int stride = format.getVertexSize();
            assertEquals(24, stride);
            for (int i = 0; i < data.drawState().vertexCount(); i++) {
                int p = i * stride;
                float x = vertices.getFloat(p), y = vertices.getFloat(p + 4), z = vertices.getFloat(p + 8);
                assertTrue(Float.isFinite(x + y + z));
                assertFalse(x > controller + .5 && x < controller + 3.5 && y > -1.5 && y < 1.5 && Math.abs(z) < 2.5);
                west |= x < -110;
                northBay |= x > 115 && y > 8 && z < -15;
                southBay |= x > 115 && y > 8 && z > 15;
                int id = Byte.toUnsignedInt(vertices.get(p + 15));
                if (id < CONSOLE) continue;
                BlockPos cell = id == CONSOLE ? layout.controller() :
                        id == EXPANSION ? layout.dockKey() : ports.get(id - PORT);
                boolean up = Byte.toUnsignedInt(vertices.get(p + 13)) == 255;
                double u = vertices.getFloat(p + 16), v = vertices.getFloat(p + 20);
                assertTrue(Math.abs(x - cell.getX()) <= .5 && Math.abs(y - cell.getY()) <= .5
                        && Math.abs(z - cell.getZ()) <= .5, cell::toString);
                double radius = id == CONSOLE ? .368 * 1.23 : .368;
                assertEquals(1, u * u + v * v, 1e-6);
                assertEquals(cell.getX() + (up ? -v * radius : .5), x, 1e-5);
                assertEquals(cell.getY() + (up ? .5 : v * radius), y, 1e-5);
                assertEquals(cell.getZ() - u * radius, z, 1e-5);
                (up ? top : front)[id]++;
            }
        } finally {
            data.release();
        }
        assertEquals(layout.universal(), west);
        assertEquals(bays, northBay);
        assertEquals(bays, southBay);
        assertEquals(28, front[CONSOLE]);
        assertEquals(bays ? 28 : 0, front[EXPANSION]);
        for (int i = 0; i < ports.size(); i++) {
            assertEquals(28, front[PORT + i]);
            assertEquals(ports.get(i).getX() == controller + 3 ? 28 : 0, top[PORT + i]);
        }
    }

    @Test
    void serviceFieldsDoNotOverlapAtTenHatchBoundaries() {
        int[] services = new int[4];
        for (int i = 0; i < 34; i++) HelioliftDockMesh.pack(services, i, i % 7);
        for (int i = 0; i < 34; i++) assertEquals(i % 7, services[i / 10] >> (3 * (i % 10)) & 7);
    }

    @ParameterizedTest
    @MethodSource("layouts")
    void hullContactsAndBridgeStopsMeetTheActualHitFaces(HelioliftLayout layout) {
        var staging = new BufferBuilder(1 << 18);
        staging.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        try (var dock = new HelioliftDockMesh(layout)) {
            dock.write(staging);
        }
        var data = staging.end();
        try {
            var vertices = data.vertexBuffer().order(ByteOrder.nativeOrder());
            if (layout.universal()) {
                for (int side : new int[]{-1, 1}) {
                    for (float z : new float[]{-.8f, 0, .8f}) {
                        assertTrue(layout.findBuild(new BlockPos(side * 103, -1, Math.round(z))) >= 0);
                        // Feet at -2.5, standing eye height 1.62, looking down the bridge.
                        var eye = new Vector3f(side * 101, -.88f, z);
                        assertEquals(1.5f, hit(vertices, eye, new Vector3f(side, 0, 0)), .05f);
                    }
                }
            }
            var contacts = new HashSet<BlockPos>();
            layout.forEachPort((host, outside) -> {
                assertEquals("port", layout.material(layout.find(host)));
                assertTrue(contacts.add(host.relative(outside)));
                var eye = new Vector3f(host.getX(), host.getY(), host.getZ()).fma(2, outside.step());
                assertEquals(1.5f, hit(vertices, eye, outside.getOpposite().step()), 1e-5f, host::toString);
            });
            assertEquals(5, contacts.size());
        } finally {
            data.release();
        }
    }

    private static float hit(ByteBuffer vertices, Vector3f eye, Vector3f ray) {
        int stride = DefaultVertexFormat.POSITION_COLOR_TEX.getVertexSize();
        var a = new Vector3f();
        var b = new Vector3f();
        var c = new Vector3f();
        var d = new Vector3f();
        float nearest = Float.POSITIVE_INFINITY;
        for (int i = 0; i < vertices.limit(); i += stride * 4) {
            a.set(i, vertices);
            b.set(i + stride, vertices);
            c.set(i + 2 * stride, vertices);
            d.set(i + 3 * stride, vertices);
            float first = Intersectionf.intersectRayTriangle(eye, ray, a, b, c, 1e-6f);
            float second = Intersectionf.intersectRayTriangle(eye, ray, c, d, a, 1e-6f);
            if (first >= 0) nearest = Math.min(nearest, first);
            if (second >= 0) nearest = Math.min(nearest, second);
        }
        return nearest;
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

    private static int channels(HelioliftLayout layout, Predicate<BlockPos> lens, Predicate<BlockPos> clear) {
        int mask = 0;
        for (int i = 0; i < layout.beams().size(); i++) {
            if (firstIssue(layout.beams().get(i), lens, clear) == null) mask |= 1 << i;
        }
        return mask;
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
        var first = beams.getFirst();
        assertEquals(first.source(), firstIssue(first, p -> false, p -> false));
        assertEquals(first.sink(), firstIssue(first, first.source()::equals, p -> false));
        assertEquals(first.path().getFirst(), firstIssue(first, p -> true, p -> false));
        assertNull(firstIssue(first, p -> true, p -> true));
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
}
