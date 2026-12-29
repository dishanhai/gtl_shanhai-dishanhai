package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftRenderer;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.*;
import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftObservatory.BlockView;
import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftObservatory.Frame;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.opengl.GL33C.*;

/** Offscreen readback of the production GLSL, camera, HLR1 geometry, AA resolve and composite. */
@EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
class HelioliftObservatoryGlTest {
    private static final String OUTPUT = "gt_shanhai.test.helioliftFrames";
    private static final Frame RED = new Frame(View.MATCH, Spectrum.O, 6, false, false, 255, -1, -128);
    private static long window;
    private static int target, color;
    private static final HelioliftCamera camera = new HelioliftCamera();

    @BeforeAll static void open() {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        window = glfwCreateWindow(64, 64, "Heliolift optical test", 0, 0);
        assertNotEquals(0L, window);
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        System.out.println(glGetString(GL_RENDERER) + " " + glGetString(GL_VERSION));
        target = glGenFramebuffers();
        color = glGenRenderbuffers();
        glDisable(GL_DITHER);
    }

    @AfterAll static void finish() {
        if (window == 0) return;
        glDeleteRenderbuffers(color);
        glDeleteFramebuffers(target);
        GL.setCapabilities(null);
        glfwMakeContextCurrent(0);
        glfwDestroyWindow(window);
        glfwTerminate();
    }

    private static InputStream resource(String path) throws IOException {
        var input = HelioliftObservatoryGlTest.class.getResourceAsStream("/assets/gt_shanhai/shaders/heliolift/" + path);
        if (input == null) throw new IOException(path);
        return input;
    }

    private static void setup(int w, int h) {
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glBindRenderbuffer(GL_RENDERBUFFER, color);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, w, h);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
        assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
        glClearBufferfv(GL_COLOR, 0, new float[4]);
        assertEquals(0, glGetError());
    }

    private static int[] render(HelioliftObservatory renderer, Frame frame, int w, int h) throws IOException {
        setup(w, h);
        renderer.draw(HelioliftObservatoryGlTest::resource, 0, 0, w, h, camera, frame);
        assertEquals(GL_NO_ERROR, glGetError());
        int[] rgba = new int[w * h];
        glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_BYTE, rgba);
        assertEquals(GL_NO_ERROR, glGetError());
        return rgba;
    }

    private static long changes(int[] source, int[] other) {
        long count = 0;
        for (int i = 0; i < source.length; i++) if (source[i] != other[i]) count++;
        return count;
    }

    private static int[] world(HelioliftWorldArt art, HelioliftLayout layout, Matrix4f view, int mask, float depth) {
        glViewport(0, 0, 640, 400);
        glClearBufferfv(GL_COLOR, 0, new float[]{.2f, .4f, .6f, .8f});
        glClearBufferfv(GL_DEPTH, 0, new float[]{depth, 0, 0, 0});
        var projection = new Matrix4f().setPerspective(1.22f, 1.6f, .05f, 900);
        assertTrue(art.draw(layout, view, projection, 6, mask));
        int[] rgba = new int[640 * 400];
        glReadPixels(0, 0, 640, 400, GL_BGRA, GL_UNSIGNED_BYTE, rgba);
        assertEquals(GL_NO_ERROR, glGetError());
        return rgba;
    }

    @Test void miniatureRespectsDepthAndPlaybackWithoutChangingTheStation() {
        setup(640, 400);
        int depth = glGenRenderbuffers();
        try (var art = new HelioliftWorldArt(HelioliftObservatoryGlTest::resource)) {
            glBindRenderbuffer(GL_RENDERBUFFER, depth);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, 640, 400);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            var station = HelioliftLayout.expanded();
            var worldView = new Matrix4f().setLookAt(100, 83, 112, 0, 0, 0, 0, 1, 0);
            int[] before = world(art, station, worldView, 255, 1);

            var view = new Matrix4f().translation(0, 0, -1.5f).rotateX(.25f).rotateY(-.37f);
            var projection = new Matrix4f().setPerspective(1.22f, 1.6f, .05f, 900);
            // A sphere of radius half a block, seen from 1.5 blocks away, plus a raster margin.
            double limit = 200 * projection.m11() * .5 / Math.sqrt(1.5 * 1.5 - .5 * .5) + 1;
            float[] seconds = {6, 7.25f, 6, 6};
            int[][] frames = new int[seconds.length][640 * 400];
            for (int frame = 0; frame < frames.length; frame++) {
                boolean occluded = frame == frames.length - 1;
                glClearBufferfv(GL_COLOR, 0, new float[]{.2f, .4f, .6f, .8f});
                glClearBufferfv(GL_DEPTH, 0, new float[]{occluded ? .2f : 1, 0, 0, 0});
                assertTrue(art.drawMiniature(view, projection, .0038f, seconds[frame]));
                assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                assertEquals(target, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
                glReadPixels(0, 0, 640, 400, GL_BGRA, GL_UNSIGNED_BYTE, frames[frame]);
                float[] z = new float[1];
                glReadPixels(320, 200, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, z);
                assertEquals(GL_NO_ERROR, glGetError());
                if (occluded) assertEquals(.2f, z[0], .00001f);
                else assertTrue(z[0] > .9f && z[0] < 1, "the shell must write depth");
                int pixels = 0;
                for (int i = 0; i < frames[frame].length; i++) {
                    if (frames[frame][i] == 0xcc336699) continue;
                    double x = i % 640 + .5 - 320, y = i / 640 + .5 - 200;
                    assertTrue(x * x + y * y <= limit * limit, "light escaped the one-block display");
                    pixels++;
                }
                if (occluded) assertEquals(0, pixels, "foreground must hide the entire projection");
                else assertTrue(pixels > 2000, "the HLR1 shell must be visible");
            }
            assertTrue(changes(frames[0], frames[1]) > 200, "the display clock drives the emitters");
            assertArrayEquals(frames[0], frames[2], "the same clock value must restore the same frame");
            assertArrayEquals(before, world(art, station, worldView, 255, 1), "shared shader state leaked");
        } finally {
            glDeleteRenderbuffers(depth);
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test void worldSharesDepthWithTerrainWithoutDrawingTheTerminalBackground() {
        setup(640, 400);
        int depth = glGenTextures();
        try (var art = new HelioliftWorldArt(HelioliftObservatoryGlTest::resource)) {
            glBindTexture(GL_TEXTURE_2D, depth);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32, 640, 400, 0, GL_DEPTH_COMPONENT, GL_FLOAT, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
            glBindTexture(GL_TEXTURE_2D, 0);
            var view = new Matrix4f().setLookAt(100, 83, 112, 0, 0, 0, 0, 1, 0);
            var standard = HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
            var station = HelioliftLayout.unified();
            for (var layout : new HelioliftLayout[]{standard, HelioliftLayout.of(HelioliftLayout.Tier.AB),
                    HelioliftLayout.of(HelioliftLayout.Tier.O), station, HelioliftLayout.expanded()}) {
                int[] unlit = world(art, layout, view, 0, 1);
                int[] lit = world(art, layout, view, (1 << layout.beams().size()) - 1, 1);
                assertTrue(changes(unlit, lit) > 200);
                assertEquals(0xcc336699, lit[0]);
                assertTrue(Arrays.stream(lit).allMatch(p -> (p >>> 24) == 204));
                float[] z = new float[1];
                glReadPixels(320, 200, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, z);
                assertTrue(z[0] > .9f && z[0] < 1, "opaque geometry masks later world layers");
            }
            assertArrayEquals(world(art, standard, view, 63, 1), world(art, standard, view, 255, 1));
            int[] occluded = world(art, station, view, 255, .2f);
            assertTrue(Arrays.stream(occluded).allMatch(p -> p == 0xcc336699));
            float[] z = new float[1];
            glReadPixels(320, 200, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, z);
            assertEquals(.2f, z[0], .00001f);
            int[] inside = world(art, station, new Matrix4f(), 255, 1);
            assertTrue(Arrays.stream(inside).noneMatch(p -> p == 0xcc336699));
            assertTrue(Arrays.stream(inside).filter(p -> (p >> 16 & 255) < 128).count() > inside.length / 4);
            assertTrue(glIsTexture(depth));
        } finally {
            glDeleteTextures(depth);
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingDepthAtAnUnmaskedStationRestoresPreviouslyMaskedNeighbours() throws ReflectiveOperationException {
        setup(64, 64);
        glViewport(0, 0, 64, 64);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, 0);
        var renderer = HelioliftRenderer.class;
        var field = renderer.getDeclaredField("SITES");
        field.setAccessible(true);
        var sites = (Map<BlockPos, Object>) field.get(null);
        assertTrue(sites.isEmpty());
        var type = Class.forName(renderer.getName() + "$Site");
        var create = type.getDeclaredConstructor(BlockPos.class, HelioliftLayout.class);
        var submitted = type.getDeclaredField("submitted");
        var hidden = type.getDeclaredField("hidden");
        var draw = renderer.getDeclaredMethod("draw", ClientLevel.class, float.class);
        var reset = renderer.getDeclaredMethod("reset");
        var art = renderer.getDeclaredField("art");
        for (var member : new java.lang.reflect.AccessibleObject[]{create, submitted, hidden, draw, reset, art})
            member.setAccessible(true);
        try {
            for (int i = 0; i < 3; i++) {
                var pos = new BlockPos(300 * i, 120, 0);
                sites.put(pos, create.newInstance(pos, HelioliftLayout.unified()));
            }
            // Draw order is determined by the renderer, not by insertion order.
            var order = sites.values().toArray();
            for (boolean alreadyMasked : new boolean[]{false, true}) {
                for (int i = 0; i < order.length; i++) {
                    submitted.setBoolean(order[i], i < 2);
                    hidden.setBoolean(order[i], i > 0 || alreadyMasked);
                }
                draw.invoke(null, null, 1f);
                for (var site : order) assertFalse(hidden.getBoolean(site));
                assertFalse(((HelioliftWorldArt) art.get(null)).requiresReload());
                assertEquals(3, sites.size());
            }
        } finally {
            reset.invoke(null);
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test void missingDepthOnlyRejectsTheCurrentFrameAndBadResourcesWaitForReload() {
        setup(640, 400);
        glViewport(0, 0, 640, 400);
        int depth = glGenRenderbuffers();
        var view = new Matrix4f().translation(0, 0, -220);
        var projection = new Matrix4f().setPerspective(1.22f, 1.6f, .05f, 900);
        var station = HelioliftLayout.unified();
        var reads = new AtomicInteger();
        var draws = new AtomicInteger();
        Runnable dock = () -> {
            assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            assertTrue(reads.get() > 1);
            glClearBufferfv(GL_DEPTH, 0, new float[]{.2f, 0, 0, 0});
            draws.incrementAndGet();
        };
        try (var art = new HelioliftWorldArt(path -> {
            if (reads.getAndIncrement() == 0) throw new IOException("missing world shader probe");
            return resource(path);
        })) {
            assertFalse(art.draw(station, view, projection, 6, 255, dock));
            assertFalse(art.requiresReload());
            assertEquals(0, reads.get());
            glBindRenderbuffer(GL_RENDERBUFFER, depth);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, 640, 400);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
            assertFalse(art.draw(station, view, projection, 6, 255, dock));
            assertTrue(art.requiresReload());
            assertFalse(art.draw(station, view, projection, 6, 255, dock));
            assertEquals(1, reads.get());
            assertEquals(0, draws.get());
            assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            int[] pixel = new int[1];
            glReadPixels(320, 200, 1, 1, GL_BGRA, GL_UNSIGNED_BYTE, pixel);
            assertEquals(0, pixel[0]);
            art.close();
            assertFalse(art.requiresReload());
            assertTrue(art.draw(station, view, projection, 6, 255, dock));
            assertEquals(1, draws.get());
            glReadPixels(320, 200, 1, 1, GL_BGRA, GL_UNSIGNED_BYTE, pixel);
            assertEquals(0, pixel[0], "deck depth must precede optical solids");
            var original = world(art, station, view, 255, 1);
            int loaded = reads.get();
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, 0);
            assertFalse(art.draw(station, view, projection, 6, 255, dock));
            assertFalse(art.requiresReload());
            assertEquals(1, draws.get());
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
            assertArrayEquals(original, world(art, station, view, 255, 1));
            assertEquals(loaded, reads.get());
        } finally {
            glDeleteRenderbuffers(depth);
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test void worldRebindsTheCurrentDepthAttachmentAndRestoresStateOnRejectedOrBrokenTargets() throws IOException {
        setup(384, 256);
        int depth = glGenRenderbuffers();
        var frame = new Frame(View.OVERVIEW, Spectrum.B, 6, true, false, 255, -1, -128);
        var view = new Matrix4f().translation(0, 0, -200);
        var projection = new Matrix4f().setPerspective(1.2f, 1.5f, .05f, 900);
        try (var renderer = new HelioliftObservatory(true)) {
            glViewport(8, 6, 368, 240);
            glScissor(7, 3, 16, 31);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
            assertFalse(renderer.drawWorld(HelioliftObservatoryGlTest::resource, frame, view, projection, 39));
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, 0);
            assertFalse(renderer.drawWorld(HelioliftObservatoryGlTest::resource, frame, view, projection, 39));
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
            for (int samples : new int[]{0, 4, 0}) {
                glBindRenderbuffer(GL_RENDERBUFFER, color);
                glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_RGBA8, 384, 256);
                glBindRenderbuffer(GL_RENDERBUFFER, depth);
                glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_DEPTH24_STENCIL8, 384, 256);
                glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, depth);
                assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER));
                glClearBufferfv(GL_DEPTH, 0, new float[]{1, 0, 0, 0});
                glDepthMask(false);
                if (samples == 4) {
                    renderer.close();
                    assertThrows(IOException.class, () -> renderer.drawWorld(path -> {
                        if (path.equals("observatory.bin.gz")) throw new IOException("world resource probe");
                        return resource(path);
                    }, frame, view, projection, 39));
                    renderer.close();
                    assertFalse(glGetBoolean(GL_DEPTH_WRITEMASK));
                    assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                    assertEquals(0, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
                }
                assertTrue(renderer.drawWorld(HelioliftObservatoryGlTest::resource, frame, view, projection, 39));
                assertFalse(glGetBoolean(GL_DEPTH_WRITEMASK));
                assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                assertEquals(0, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
                assertEquals(depth, glGetInteger(GL_RENDERBUFFER_BINDING));
                assertEquals(depth, glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                        GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME));
                int[] values = new int[4];
                glGetIntegerv(GL_VIEWPORT, values);
                assertArrayEquals(new int[]{8, 6, 368, 240}, values);
                glGetIntegerv(GL_SCISSOR_BOX, values);
                assertArrayEquals(new int[]{7, 3, 16, 31}, values);
                assertEquals(GL_NO_ERROR, glGetError());
                glDepthMask(true);
            }
        } finally {
            glDepthMask(true);
            glBindFramebuffer(GL_FRAMEBUFFER, target);
            glDeleteRenderbuffers(depth);
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    private static int geometry(HelioliftObservatory renderer, Frame frame, int width, int height) throws IOException {
        setup(width, height);
        int query = glGenQueries();
        try {
            glBeginQuery(GL_PRIMITIVES_GENERATED, query);
            try {
                renderer.draw(HelioliftObservatoryGlTest::resource, 0, 0, width, height, camera, frame);
            } finally {
                glEndQuery(GL_PRIMITIVES_GENERATED);
            }
            int primitives = glGetQueryObjectui(query, GL_QUERY_RESULT);
            assertEquals(GL_NO_ERROR, glGetError());
            return primitives;
        } finally {
            glDeleteQueries(query);
        }
    }

    @Test void onlyAnUnchangedShellCanSkipItsTrianglesAndEmittersRemainLive() throws IOException {
        var first = new Frame(View.OVERVIEW, Spectrum.G, 6, true, false, 243, -1, -128);
        var next = new Frame(View.OVERVIEW, Spectrum.G, 6.01f, true, false, 243, -1, -128);
        var scan = new Frame(View.OVERVIEW, Spectrum.G, 6.02f, true, false, 243, -1, .2f);
        try (var renderer = new HelioliftObservatory()) {
            int full = geometry(renderer, first, 512, 444);
            int[] original = render(renderer, first, 512, 444);
            int moving = geometry(renderer, next, 512, 444);
            int[] advanced = render(renderer, next, 512, 444);
            assertTrue(full - moving >= 631_400, "rig and shield must be skipped together");
            assertTrue(moving > 72_000, "streams and photosphere must still move");
            assertTrue(changes(original, advanced) > 100);
            assertEquals(1, geometry(renderer, next, 512, 444), "only the composite should remain");
            assertEquals(full, geometry(renderer, scan, 512, 444));
            assertEquals(full, geometry(renderer, first, 512, 444));
            assertArrayEquals(original, render(renderer, first, 512, 444));
            camera.begin();
            camera.turn(.11f, .03f);
            assertEquals(full, geometry(renderer, next, 512, 444));
            camera.end(true);
            assertArrayEquals(original, render(renderer, first, 512, 444));
            camera.magnify(1);
            assertEquals(full, geometry(renderer, next, 512, 444));
            assertEquals(full, geometry(renderer, next, 511, 443));
            camera.reset();
            assertArrayEquals(original, render(renderer, first, 512, 444));
            renderer.close();
            assertArrayEquals(original, render(renderer, first, 512, 444));
        } finally {
            camera.reset();
        }
    }

    @Test void stationaryBlockCacheDoesNotSurviveSelectionOrOpticalViewChanges() throws IOException {
        var layout = HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
        var frame = new Frame(View.OVERVIEW, Spectrum.G, 6, true, false, 243, -1, -128);
        var first = new BlockView(layout, 2, 0, 0, 0, 150, 110, 106);
        var selected = new BlockView(layout, 8, 0, 0, 0, 150, 110, 106);
        var shifted = new BlockView(layout, 8, 0, 1, 0, 151, 110, 106);
        var draws = new AtomicInteger();
        try (var renderer = new HelioliftObservatory()) {
            int[] optical = render(renderer, frame, 300, 220);
            for (var blocks : new BlockView[]{first, first, selected, shifted}) {
                renderer.draw(HelioliftObservatoryGlTest::resource, 0, 0, 300, 220, camera, frame,
                        blocks, draws::incrementAndGet);
            }
            assertEquals(3, draws.get());
            assertArrayEquals(optical, render(renderer, frame, 300, 220));
            renderer.draw(HelioliftObservatoryGlTest::resource, 0, 0, 300, 220, camera, frame,
                    shifted, draws::incrementAndGet);
            assertEquals(4, draws.get());
            assertEquals(GL_NO_ERROR, glGetError());
        }
    }

    @Test void eightChannelsAreIndependentAndSelectionCannotRelightAnAbsentPath() throws IOException {
        try (var renderer = new HelioliftObservatory()) {
            int[] unlit = render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 0, -1, -128), 512, 444);
            assertEquals(0, unlit[0] >>> 24);
            assertEquals(255, unlit[222 * 512 + 256] >>> 24);
            for (int i = 0; i < 8; i++) {
                camera.reset();
                double axis = i < 4 ? ((i == 0 || i == 3) ? 0 : Math.PI) : i < 6 ? 0 : (i == 6 ? 1 : -1) * 1.571;
                camera.turn((float) (.880476 - axis - .53), (i == 0 || i == 2 || i == 4) ? .04f : -.88f);
                int[] off = render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 0, -1, -128), 512, 444);
                int[] blocked = render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 0, i, -128), 512, 444);
                assertArrayEquals(off, blocked);
                int[] lit = render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 1 << i, -1, -128), 512, 444);
                int[] focus = render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 1 << i, i, -128), 512, 444);
                assertTrue(changes(off, lit) > 32, "missing channel " + i);
                assertTrue(changes(lit, focus) > 32, "missing selection " + i);
            }
        } finally {
            camera.reset();
        }
    }

    @Test void beamHitRequiresVisibleCoreSamplesAndCannotChangeAnyPixel() throws IOException {
        var desk = new HelioliftDesk(640, 360);
        int width = desk.getSplit() - desk.getViewportX(), height = desk.getDock() - desk.getHead();
        var frame = new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 255, -1, -128);
        var lens = new HelioliftLens();
        lens.update(3 * width, 3 * height, View.OVERVIEW, Spectrum.O, camera);
        try (var renderer = new HelioliftObservatory()) {
            int[] original = render(renderer, frame, 3 * width, 3 * height);
            glScissor(13, 19, 115, 97);
            int visible = 0, hidden = 0;
            for (int channel = 0; channel < 8; channel++) {
                var p = HelioliftProjection.axis(lens, HelioliftProjection.outlet(8, channel), 1.061, .62);
                int x = desk.getViewportX() + (int) (p.x * width), y = desk.getHead() + (int) (p.y * height);
                assertEquals(-1, renderer.hover(desk, camera, 8, 255, x, y));
                assertArrayEquals(original, render(renderer, frame, 3 * width, 3 * height));
                glFinish(); // tests only. The UI polls GL_QUERY_RESULT_AVAILABLE on later frames.
                int found = renderer.hover(desk, camera, 8, 255, x, y);
                if (found >= 0) {
                    assertEquals(channel, found);
                    visible++;
                } else hidden++;
                assertEquals(-1, renderer.hover(desk, camera, 8, 255 ^ (1 << channel), x, y));
                assertEquals(-1, renderer.hover(desk, camera, 8, 0, x, y));
                assertEquals(-1, renderer.hover(desk, camera, 8, 255, -1, -1));
                int[] box = new int[4];
                glGetIntegerv(GL_SCISSOR_BOX, box);
                assertArrayEquals(new int[]{13, 19, 115, 97}, box);
            }
            assertTrue(visible >= 4, "front beams " + visible);
            assertTrue(hidden > 0, "back of the star should mask at least one core");
            assertEquals(GL_NO_ERROR, glGetError());
        }
    }

    private static int[] sweep(HelioliftObservatory renderer, float layer) throws IOException {
        // Freeze the camera and emitters so only the moving band can change the pixels.
        return render(renderer, new Frame(View.OVERVIEW, Spectrum.O, 6, true, false, 255, -1, layer), 512, 444);
    }

    @Test void surveyEntersAndLeavesOutsideTheHullWithoutFlashingTheEquator() throws IOException {
        try (var renderer = new HelioliftObservatory()) {
            int[] idle = sweep(renderer, -128);
            assertArrayEquals(idle, sweep(renderer, -.59f * 3.6f));
            int[] before = sweep(renderer, -.03f);
            int[] centre = sweep(renderer, 0);
            int[] after = sweep(renderer, .03f);
            int dimmed = 0, lit = 0, jump = 0;
            for (int i = 0; i < idle.length; i++) {
                int red = centre[i] >> 16 & 255;
                int dr = red - (idle[i] >> 16 & 255);
                int dg = (centre[i] >> 8 & 255) - (idle[i] >> 8 & 255);
                if (dr < -8 || dg < -8) dimmed++;
                if (dr > 15 && dg > 6) lit++;
                jump = Math.max(jump, Math.abs(red - (before[i] >> 16 & 255)));
                jump = Math.max(jump, Math.abs(red - (after[i] >> 16 & 255)));
            }
            assertTrue(lit > 200, "missing warm sweep: " + lit);
            assertTrue(dimmed < idle.length / 100, "darkened the unscanned hull: " + dimmed);
            assertTrue(jump < 85, "peak red change across .03 stellar radii: " + jump);
            assertArrayEquals(idle, sweep(renderer, .59f * 3.6f));
            assertArrayEquals(idle, sweep(renderer, -128));
        }
    }

    @Test void nativeResolutionAndMotion() throws IOException {
        try (var renderer = new HelioliftObservatory()) {
            int[] red = render(renderer, RED, 1131, 833);
            assertTrue(Arrays.stream(red).allMatch(p -> (p >>> 24) == 255));
            assertTrue(Arrays.stream(red).filter(p -> (p >> 16 & 255) > 180 && (p >> 8 & 255) < 100).count() > 400);
            assertTrue(Arrays.stream(red).filter(p -> (p & 255) > 210 && (p >> 16 & 255) > 180).count() > 10_000);
            int[] later = render(renderer, new Frame(View.MATCH, Spectrum.O, 7, false, false, 255, -1, -128), 1131, 833);
            assertTrue(changes(red, later) > 30_000);
            int[] scan = render(renderer, new Frame(View.MATCH, Spectrum.O, 6, false, false, 255, -1, 0), 1131, 833);
            assertTrue(changes(red, scan) > 10_000);
            assertArrayEquals(red, render(renderer, RED, 1131, 833));
            camera.turn(.42f, -.3f);
            assertTrue(changes(red, render(renderer, RED, 1131, 833)) > red.length * .7);
            camera.reset();
            int[] small = render(renderer, new Frame(View.OVERVIEW, Spectrum.G, 6, true, true, 63, -1, -128), 165, 101);
            assertTrue(Arrays.stream(small).anyMatch(p -> (p & 255) >= 120));
            assertArrayEquals(red, render(renderer, RED, 1131, 833));
        } finally {
            camera.reset();
        }
    }

    @Test void restoresSeparateFramebuffersPixelStoreSamplersAndRasterStateEvenOnFailedLoad() throws IOException {
        setup(123, 87);
        int vao = glGenVertexArrays(), tex = glGenTextures(), pbo = glGenBuffers();
        int sampler = GL.getCapabilities().glBindSampler != 0 ? glGenSamplers() : 0;
        try (var renderer = new HelioliftObservatory()) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
            glBindVertexArray(vao);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pbo);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, 2);
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 128);
            glActiveTexture(GL_TEXTURE5);
            glBindTexture(GL_TEXTURE_2D, tex);
            if (sampler != 0) glBindSampler(5, sampler);
            glViewport(3, 5, 103, 81);
            glEnable(GL_SCISSOR_TEST);
            glScissor(2, 6, 57, 41);
            glEnable(GL_BLEND);
            glBlendEquationSeparate(GL_FUNC_SUBTRACT, GL_FUNC_REVERSE_SUBTRACT);
            glDepthMask(false);
            glColorMask(false, true, false, true);
            assertThrows(IOException.class, () -> renderer.draw(path -> {
                if (path.equals("observatory.bin.gz")) throw new IOException("probe");
                return resource(path);
            }, 0, 0, 123, 87, camera, RED));
            assertEquals(0, glGetError());
            renderer.draw(HelioliftObservatoryGlTest::resource, 0, 0, 123, 87, camera, RED);
            assertEquals(0, glGetError());
            assertEquals(0, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
            assertEquals(target, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            assertEquals(vao, glGetInteger(GL_VERTEX_ARRAY_BINDING));
            assertEquals(GL_TEXTURE5, glGetInteger(GL_ACTIVE_TEXTURE));
            assertEquals(tex, glGetInteger(GL_TEXTURE_BINDING_2D));
            assertEquals(pbo, glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING));
            assertEquals(2, glGetInteger(GL_UNPACK_SKIP_IMAGES));
            assertEquals(128, glGetInteger(GL_UNPACK_IMAGE_HEIGHT));
            if (sampler != 0) assertEquals(sampler, glGetInteger(GL_SAMPLER_BINDING));
            assertTrue(glIsEnabled(GL_SCISSOR_TEST));
            assertTrue(glIsEnabled(GL_BLEND));
            assertFalse(glGetBoolean(GL_DEPTH_WRITEMASK));
            assertEquals(GL_FUNC_REVERSE_SUBTRACT, glGetInteger(GL_BLEND_EQUATION_ALPHA));
            int[] values = new int[4];
            glGetIntegerv(GL_VIEWPORT, values);
            assertArrayEquals(new int[]{3,5,103,81}, values);
            glGetIntegerv(GL_COLOR_WRITEMASK, values);
            assertArrayEquals(new int[]{0,1,0,1}, values);
        } finally {
            glDeleteVertexArrays(vao);
            glDeleteTextures(tex);
            glDeleteBuffers(pbo);
            if (sampler != 0) glDeleteSamplers(sampler);
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, 0);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glDepthMask(true);
            glColorMask(true, true, true, true);
            glActiveTexture(GL_TEXTURE0);
        }
    }

    @Test void aLinkedButIncompatiblePackIsRejectedBeforeUniformUploadAndCanBeReloaded() throws IOException {
        setup(410, 250);
        try (var renderer = new HelioliftObservatory()) {
            var err = assertThrows(IOException.class, () -> renderer.draw(name -> {
                if (!name.equals("down.fsh")) return resource(name);
                try (var source = resource(name)) {
                    var text = new String(source.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                            .replace("uniform float threshold;", "uniform vec2 threshold;")
                            .replace("peak), threshold)", "peak), threshold.x)");
                    return new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }, 0, 0, 410, 250, camera, RED));
            assertEquals("Incompatible heliolift uniform threshold", err.getMessage());
            assertEquals(GL_NO_ERROR, glGetError());
            var recovered = render(renderer, RED, 410, 250);
            assertTrue(Arrays.stream(recovered).allMatch(pixel -> pixel >>> 24 == 255));
        }
    }

    @Test @EnabledIfSystemProperty(named = OUTPUT, matches = ".+")
    void referenceFrames() throws IOException {
        try (var renderer = new HelioliftObservatory()) {
            save(renderer, "View", 1131, 833, RED);
            save(renderer, "4K", 3840, 2160, new Frame(View.OVERVIEW, Spectrum.O, 6, false, false, 255, -1, -128));
            save(renderer, "G", 2560, 1440, new Frame(View.OVERVIEW, Spectrum.G, 6, false, false, 255, -1, -128));
            save(renderer, "Detail", 2560, 1440, new Frame(View.DETAIL, Spectrum.O, 14.6f, false, false, 255, -1, -128));
            save(renderer, "Section", 2560, 1440, new Frame(View.SECTION, Spectrum.O, 23, false, false, 255, -1, -128));
        }
    }

    private static void save(HelioliftObservatory renderer, String name, int w, int h, Frame frame) throws IOException {
        int[] pixels = render(renderer, frame, w, h);
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) image.setRGB(0, y, w, 1, pixels, (h - 1 - y) * w, w);
        var file = Path.of(System.getProperty(OUTPUT)).resolve(name + ".png");
        Files.createDirectories(file.getParent());
        assertTrue(ImageIO.write(image, "png", file.toFile()));
    }
}
