package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallMiniatureSamples.Region;
import com.dishanhai.gt_shanhai.common.block.StellarMiniatureBlockEntity.Playback;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallMiniatureSamples.bounds;
import static com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearMiniatureRenderer.frame;
import static com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearMiniatureRenderer.model;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSpearMiniatureRendererTest {
    @Test
    void forgeCanLoadTheItemSubscriberBeforeRegistrateAndTheCreativeTab() {
        assertDoesNotThrow(() -> Class.forName(StarfallSpearMiniatureItemRenderer.class.getName()));
    }

    @Test
    void allFourMeshBatchesFitAboveThePedestalAlongTheBlockDiagonal() throws IOException {
        var pose = model(new Matrix4f());
        var star = pose.transformPosition(new Vector3f());
        var gate = pose.transformPosition(new Vector3f(StarfallSpearLayout.GATE, 0, 0));
        assertEquals(star.x, star.z, 1e-6f);
        assertEquals(gate.x, gate.z, 1e-6f);
        assertEquals(star.y, gate.y, 1e-6f);
        assertTrue(star.x < .5f && gate.x > .5f);
        assertEquals(.8008f, star.distance(gate), 1e-6f);
        float scale = pose.transformDirection(new Vector3f(1, 0, 0)).length();
        assertInside(star, 15 * scale, 0);
        assertInside(pose.transformPosition(new Vector3f(3, 0, 0)), 4.5f * scale, 0);
        assertInside(gate, 1.75f * scale, 0);
        // Only the soft edge of the gate flash and the primary exhaust may spill outside.
        assertInside(gate, 10 * scale, 1f / 16);
        for (var axis : StarfallSpearLayout.AXES) {
            var end = new Vector3f((float) axis.x(), (float) axis.y(), (float) axis.z());
            end.mul(axis.primary() ? 42.8f : 28.3f);
            assertInside(pose.transformPosition(end), (axis.primary() ? 2.25f : 1.35f) * scale,
                    axis.primary() ? 1f / 16 : 0);
        }

        var obj = Path.of("src/main/resources/assets/gt_shanhai/models/obj/starfall_spear/starfall_spear.obj");
        try (var reader = Files.newBufferedReader(obj); var mesh = StarfallSpearMesh.parse(reader)) {
            var buffer = new BufferBuilder(1 << 18);
            var format = DefaultVertexFormat.POSITION_COLOR_TEX;
            var p = new Vector3f();
            for (int batch = 0; batch < 4; batch++) {
                buffer.begin(VertexFormat.Mode.TRIANGLES, format);
                mesh.write(batch, buffer);
                var data = buffer.end();
                try {
                    var bytes = data.vertexBuffer().order(ByteOrder.nativeOrder());
                    assertTrue(data.drawState().vertexCount() > 0);
                    for (int i = 0; i < data.drawState().vertexCount(); i++) {
                        int offset = i * format.getVertexSize();
                        p.set(bytes.getFloat(offset), bytes.getFloat(offset + 4), bytes.getFloat(offset + 8));
                        assertInside(pose.transformPosition(p), 0, 0);
                    }
                } finally {
                    data.release();
                }
            }
        }
    }

    private static void assertInside(Vector3f p, float radius, float spill) {
        float margin = radius - spill - 1e-6f;
        assertTrue(p.x >= margin && p.x <= 1 - margin && p.z >= margin && p.z <= 1 - margin
                        && p.y >= 4.5f / 16 + radius && p.y <= 1 - radius,
                () -> "Outside the display volume " + p + " with radius " + radius);
    }

    private static Matrix4f viewAt(float distance) {
        return model(new Matrix4f().translation(-.5f, -.58f, -.5f - distance));
    }

    @Test
    void enlargedProjectionKeepsTheOriginalPixelPositionsAndDepthAfterCropping() {
        var projection = new Matrix4f().perspective((float) (Math.PI / 2), 16f / 9, .05f, 100);
        var view = viewAt(1.2f);
        var original = new Matrix4f(projection).mul(view);
        var region = bounds(original, 1600, 900);
        assertEquals(new Region(608, 286, 553, 328), region);
        assertEquals(2, region.factor());
        var cropped = region.crop(projection, 1600, 900).mul(view);
        for (float x : new float[]{-42.8f, 0, StarfallSpearLayout.FOCUS, StarfallSpearLayout.GATE}) {
            var a = original.transformProject(new Vector3f(x, 3, 0));
            var b = cropped.transformProject(new Vector3f(x, 3, 0));
            assertEquals((a.x + 1) * 800 - region.x(), (b.x + 1) * region.width() / 2, .001f);
            assertEquals((a.y + 1) * 450 - region.y(), (b.y + 1) * region.height() / 2, .001f);
            assertEquals(a.z, b.z, 1e-6f);
        }
    }

    @Test
    void smallSilhouettesUseSixteenSamplesAndClippedOrOversizedViewsFallBack() {
        var projection = new Matrix4f().perspective((float) (Math.PI / 2), 16f / 9, .05f, 100);
        var far = bounds(new Matrix4f(projection).mul(viewAt(32)), 1600, 900);
        assertEquals(new Region(790, 447, 20, 6), far);
        assertEquals(4, far.factor());
        assertEquals(2, new Region(0, 0, 1000, 1000).factor());
        assertEquals(1, new Region(0, 0, 1100, 1000).factor());
        assertEquals(1, new Region(0, 0, 1300, 300).factor());
        // The closest corner first crosses the near plane with positive w, then the eye plane.
        assertNull(bounds(new Matrix4f(projection).mul(viewAt(.7f)), 320, 180));
        assertNull(bounds(new Matrix4f(projection).mul(viewAt(.6f)), 320, 180));
    }

    @Test
    void blueWhiteDemoFiresForFiveSecondsThenRestsForThree() {
        for (long start : new long[]{0, 160, 4_000_000_000L}) {
            var pulse = frame(start + 25.5, false);
            assertEquals(new StarfallSpearOptics.Tint(0, 0, 0), pulse.tint());
            assertEquals(0f, pulse.stored());
            assertEquals(.55f, pulse.transit(), 1e-6f);
            assertTrue(frame(start + 31, false).flash() > .9f);
            assertEquals(.5f, frame(start + 94, false).beam(), 1e-6f);
            assertEquals(StarfallSpearOptics.frame(start + 100, 0, -1, false), frame(start + 100, false));
            assertEquals(StarfallSpearOptics.frame(start + 159, .75f, -1, false), frame(start + 159.75, false));
        }
    }

    @Test
    void firingLoopLeavesTheOrbitAndLensClocksIndependent() {
        var first = frame(25.5, false);
        var next = frame(185.5, false);
        assertEquals(first.beam(), next.beam());
        assertEquals(first.time() + 8, next.time(), 1e-6f);
        assertEquals(StarfallSpearFocus.sample(185, .5f, false), next.focus());
        assertNotEquals(first.focus(), next.focus());
        assertEquals(first.time(), frame(4825.5, false).time());
        assertNotEquals(first.focus(), frame(4825.5, false).focus());
        assertEquals(first.focus(), frame(2520.5, false).focus());
        assertNotEquals(first.time(), frame(2520.5, false).time());
    }

    @Test
    void pausingAtTheGateFlashKeepsTheFrameAndReducedMotionSuppressesTheFlash() {
        var paused = new Playback(0, 1000).rebase(1191, true);
        var flash = frame(191, false);
        assertEquals(flash, frame(paused.tick(2024.75, false), false));
        var resumed = paused.rebase(2024, false);
        var reduced = frame(resumed.tick(0, true), true);
        assertEquals(0f, reduced.time());
        assertEquals(0f, reduced.flash());
        assertEquals(StarfallSpearFocus.sample(0, 0, true), reduced.focus());
        assertTrue(reduced.beam() > 0 && reduced.beam() < flash.beam());
        assertEquals(frame(191.5, false), frame(resumed.tick(2024.5, true), false));
    }
}
