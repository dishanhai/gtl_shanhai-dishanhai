package com.dishanhai.gt_shanhai.client.gui.heliolift;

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

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.*;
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
