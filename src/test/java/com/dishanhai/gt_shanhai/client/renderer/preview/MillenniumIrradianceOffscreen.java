package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Standalone GL probe. No arguments tests source resources. Pass baseline.jar [candidate.jar] for paired timings. */
public final class MillenniumIrradianceOffscreen {
    private static final String ROOT = "assets/gt_shanhai/shaders";
    private static final int W = Integer.getInteger("width", 1920), H = Integer.getInteger("height", 1080);
    private static final int HALF_W = (W + 1) / 2, HALF_H = (H + 1) / 2;
    private static final int WIDE_W = (W + 7) / 8, WIDE_H = (H + 7) / 8;
    private static final Matrix4f PROJECTION = new Matrix4f().perspective((float) Math.toRadians(70), (float) W / H, .05f, 512);
    private final int radiance, blur, wide, depth, output;

    private static int program(Path root) throws IOException {
        int p = glCreateProgram();
        for (String ext : new String[]{"vsh", "fsh"}) {
            String source = Files.readString(root.resolve("core/millennium_bloom." + ext));
            for (String include : new String[]{"millennium_light.glsl", "millennium_irradiance.glsl"}) {
                String key = "#moj_import <gt_shanhai:" + include + ">";
                if (source.contains(key)) source = source.replace(key, Files.readString(root.resolve("include/" + include)));
            }
            int s = glCreateShader(ext.equals("vsh") ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
            glShaderSource(s, source);
            glCompileShader(s);
            if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new AssertionError(ext + " " + glGetShaderInfoLog(s));
            glAttachShader(p, s);
            glDeleteShader(s);
        }
        glBindAttribLocation(p, 0, "Position");
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(p));
        glUseProgram(p);
        glUniform1i(glGetUniformLocation(p, "Radiance"), 0);
        glUniform1i(glGetUniformLocation(p, "Blur"), 1);
        glUniform1i(glGetUniformLocation(p, "SceneDepth"), 2);
        glUniform2f(glGetUniformLocation(p, "CopyUv"), 1, 1);
        return p;
    }

    private static int jar(String file) throws IOException {
        try (var fs = FileSystems.newFileSystem(Path.of(file))) {
            return program(fs.getPath("/" + ROOT));
        }
    }

    private static int texture(int unit, int w, int h, int format) {
        int id = glGenTextures();
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, id);
        int filter = format == GL_RGBA16F ? GL_LINEAR : GL_NEAREST;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0,
                format == GL_DEPTH_COMPONENT24 ? GL_DEPTH_COMPONENT : GL_RGBA, GL_FLOAT, 0L);
        return id;
    }

    private static int target(int texture) {
        int fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Invalid FBO");
        return fbo;
    }

    private MillenniumIrradianceOffscreen() {
        glDisable(GL_DITHER);
        glBindVertexArray(glGenVertexArrays());
        glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
        glBufferData(GL_ARRAY_BUFFER, new float[]{-1,-1,0, 3,-1,0, -1,3,0}, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0L);
        glEnableVertexAttribArray(0);
        radiance = target(texture(0, W, H, GL_RGBA16F));
        blur = target(texture(1, HALF_W, HALF_H, GL_RGBA16F));
        depth = texture(2, W, H, GL_DEPTH_COMPONENT24);
        wide = target(texture(4, WIDE_W, WIDE_H, GL_RGBA16F));
        output = target(texture(5, W, H, GL_RGBA8));
        texture(3, 512, 520, GL_RGBA8);
    }

    // Camera faces -Z. A wall at z=-12 faces the camera. A separate return wall on its
    // right can shadow the receiver without crossing the camera ray. Include 4³ brick summaries.
    private void scene(boolean sky, boolean covered, boolean blocker) {
        glBindFramebuffer(GL_FRAMEBUFFER, radiance);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
        glClearDepth(sky ? 1 : .5 + .5 * (-12 * PROJECTION.m22() + PROJECTION.m32()) / 12);
        glClearColor(covered ? .24f : 0, covered ? .16f : 0, covered ? .08f : 0, covered ? 1 : 0);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        if (covered) {
            // Put bright guide strips between opaque plates so this case also exercises nonzero bloom.
            glEnable(GL_SCISSOR_TEST);
            glClearColor(.6f, .9f, 1.6f, 1);
            for (int x = 0; x < W; x += 128) {
                glScissor(x, 0, 12, H);
                glClear(GL_COLOR_BUFFER_BIT);
            }
            glDisable(GL_SCISSOR_TEST);
        }
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
        int[] blocks = new int[512 * 520];
        for (int z = 0; z < 64; z++) for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            if (z != 19 && !(blocker && x == 35)) continue;
            blocks[x + 64 * y + 4096 * z] = 0x80808080;
            int i = 262144 + x / 4 + 16 * (y / 4) + 256 * (z / 4);
            int weight = Math.min(255, (blocks[i] >>> 24) + 8);
            blocks[i] = (weight << 24) | 0x808080;
        }
        glActiveTexture(GL_TEXTURE3);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 512, 520, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, blocks);
    }

    private static int uniform(int p, String name) {
        int id = glGetUniformLocation(p, name);
        if (id < 0) throw new AssertionError("Missing " + name);
        return id;
    }

    private static void matrix(int p, String name, Matrix4f m) {
        glUniformMatrix4fv(uniform(p, name), false, m.get(new float[16]));
    }

    private static void light(int p, int grade, float x, float z, float day) {
        glUseProgram(p);
        glUniform1i(uniform(p, "LocalBlocks"), 3);
        glUniform4f(uniform(p, "ProbeSky"), 0, 0, 0, 2);
        matrix(p, "ProbeBasis", new Matrix4f().translation(32.5f, 32.5f, 32));
        matrix(p, "ClipToWorld", new Matrix4f(PROJECTION).invert());
        glUniform1i(uniform(p, "LightCount"), grade > 0 ? 1 : 0);
        glUniform4f(uniform(p, "LightFog"), 240, 320, 0, day);
        matrix(p, "LightCenters", new Matrix4f().zero().setColumn(0, new Vector4f(x, 0, z, grade)));
        matrix(p, "LightTracks", new Matrix4f().zero().setColumn(0, new Vector4f(1, 0, -1, 0)));
        matrix(p, "LightAxes", new Matrix4f().zero().setColumn(0, new Vector4f(-.6f, 0, -.8f, 0)));
    }

    private void draw(int p, int mode) {
        draw(p, mode, true);
    }

    private void draw(int p, int mode, boolean allowWide) {
        glUseProgram(p);
        int pass = uniform(p, "Pass");
        int wideSampler = glGetUniformLocation(p, "Wide");
        int enabled = glGetUniformLocation(p, "WideEnabled");
        boolean useWide = allowWide && mode == 2 && wideSampler >= 0 && enabled >= 0;
        glUniform1i(wideSampler, 0);
        glUniform1i(enabled, useWide ? 1 : 0);
        glDisable(GL_BLEND);
        if (mode == 2 || mode == 3) {
            glBindFramebuffer(GL_FRAMEBUFFER, blur);
            glViewport(0, 0, HALF_W, HALF_H);
            glUniform1i(pass, 1);
            glUniform1i(uniform(p, "Blur"), 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glUniform1i(uniform(p, "Blur"), mode == 2 || mode == 3 ? 1 : 0);
        if (useWide) {
            glBindFramebuffer(GL_FRAMEBUFFER, wide);
            glViewport(0, 0, WIDE_W, WIDE_H);
            glUniform1i(pass, 5);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glUniform1i(wideSampler, 4);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, output);
        glViewport(0, 0, W, H);
        glUniform1i(pass, mode);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    private record Pixel(int r, int g, int b) {
        int sum() { return r + g + b; }
    }

    private Pixel sample(int p, String name, int pass) {
        glBindFramebuffer(GL_FRAMEBUFFER, output);
        glClearColor(0, 0, 0, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        draw(p, pass);
        int[] rgba = new int[1];
        glReadPixels(W / 2, H / 2, 1, 1, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, rgba);
        Pixel rgb = new Pixel(rgba[0] & 255, rgba[0] >> 8 & 255, rgba[0] >> 16 & 255);
        System.out.println(name + " " + rgb);
        if (glGetError() != GL_NO_ERROR || rgba[0] >>> 24 != 255) throw new AssertionError(name);
        return rgb;
    }

    private void check(int p) {
        scene(false, false, false);
        light(p, 1, 72, 84, 0);
        Pixel red = sample(p, "night", 2);
        if (!red.equals(sample(p, "light-only", 4))) throw new AssertionError("Off-screen source changed lighting");
        light(p, 1, 72, 84, 1);
        Pixel day = sample(p, "day", 2);
        light(p, 4, 72, 84, 0);
        Pixel blue = sample(p, "blue", 2);
        if (red.r <= red.b || blue.b <= blue.r || red.sum() <= day.sum() || day.sum() == 0)
            throw new AssertionError("Incorrect colour or daylight response");
        if (sample(p, "terminal", 3).sum() != 0 || sample(p, "no-depth", 0).sum() != 0)
            throw new AssertionError("World light escaped into another path");
        glUniform4f(uniform(p, "LightFog"), 4, 10, 0, 0);
        if (sample(p, "fog", 2).sum() != 0) throw new AssertionError("Surface visible through dense fog");
        light(p, 6, 72, 84, 0);
        matrix(p, "LightAxes", new Matrix4f().zero().setColumn(0, new Vector4f(-.6f, 0, -.8f, 1)));
        Pixel gold = sample(p, "gold", 2);
        matrix(p, "LightAxes", new Matrix4f().zero().setColumn(0, new Vector4f(-.6f, 0, -.8f, 2)));
        Pixel cyan = sample(p, "cyan", 2);
        if (gold.r <= cyan.r || gold.b >= cyan.b) throw new AssertionError("Missing profile tint");
        light(p, 1, 72, -108, 0);
        if (sample(p, "back", 2).sum() != 0) throw new AssertionError("Back face lit");
        light(p, 1, 132, 164, 0);
        if (sample(p, "far", 2).sum() != 0) throw new AssertionError("Out of range");
        // The receiver is 7.52 blocks outside the side guide. Rotate the controller so the
        // same length of tube passes 11 blocks lower at the entrance, with unchanged star light.
        light(p, 5, 0, 141, 0);
        Pixel side = sample(p, "side-guide", 2);
        matrix(p, "LightTracks", new Matrix4f().zero().setColumn(0, new Vector4f(0, -1, -1, 0)));
        Pixel entrance = sample(p, "lowered-guide", 2);
        if (side.b - entrance.b < 8 || side.b - entrance.b <= side.r - entrance.r)
            throw new AssertionError("Missing blue spill from the side guide");
        // Observe the upper relay from four blocks away. Rotating by 180° selects the
        // opposite phase without changing the positions of the four pairs of coils.
        float diagonal = (float) (154 / Math.sqrt(2));
        light(p, 5, -diagonal, diagonal - 8, 0);
        matrix(p, "LightCenters", new Matrix4f().zero().setColumn(0,
                new Vector4f(-diagonal, -15.5f, diagonal - 8, 5)));
        float peak = (float) Math.PI / 4 + .33f * 15.5f;
        matrix(p, "LightTracks", new Matrix4f().zero().setColumn(0, new Vector4f(1, 0, peak, 0)));
        Pixel relay = sample(p, "relay-crest", 2);
        matrix(p, "LightTracks", new Matrix4f().zero().setColumn(0, new Vector4f(-1, 0, peak, 0)));
        Pixel trough = sample(p, "relay-trough", 2);
        matrix(p, "LightTracks", new Matrix4f().zero().setColumn(0, new Vector4f(-1, 0, -1, 0)));
        Pixel still = sample(p, "relay-still", 4);
        if (relay.g <= still.g || still.g <= trough.g || trough.r <= relay.r)
            throw new AssertionError("Relay phase or reduced motion response missing");
        light(p, 1, 72, 84, 0);
        scene(false, false, true);
        if (sample(p, "occluded", 2).sum() >= red.sum()) throw new AssertionError("Missing voxel shadow");
        scene(true, false, false);
        if (sample(p, "sky", 2).sum() != 0) throw new AssertionError("Sky lit");
        scene(false, true, false);
        Pixel covered = sample(p, "covered", 2);
        light(p, 0, 72, 84, 0);
        if (!covered.equals(sample(p, "covered-unlit", 2))) throw new AssertionError("Model lit twice");
        glBindFramebuffer(GL_FRAMEBUFFER, radiance);
        glClearColor(.12f, .08f, .04f, .5f);
        glClear(GL_COLOR_BUFFER_BIT);
        Pixel half = sample(p, "half-fog-unlit", 2);
        light(p, 1, 72, 84, 0);
        glUniform4f(uniform(p, "LightFog"), 6, 18, 0, 0);
        if (!half.equals(sample(p, "half-fog", 2))) throw new AssertionError("Fogged hull lit twice");
        scene(false, false, false);
        light(p, 0, 72, 84, 0);
        if (sample(p, "disabled", 2).sum() != 0) throw new AssertionError("Stale light");
        checkWide(p);
    }

    // An HDR emitter fills the left half. Read only the dark side, including a strip
    // beyond the reach of the original 17-tap kernel. Keep a nontrivial destination alpha.
    private static final int STRIP = 48, ROWS = 32;
    private static final int BACKGROUND = 0x4d100b08;

    private int[] strip(int p, int mode, boolean allowWide) {
        glBindFramebuffer(GL_FRAMEBUFFER, output);
        glClearColor(8/255f, 11/255f, 16/255f, 77/255f);
        glClear(GL_COLOR_BUFFER_BIT);
        draw(p, mode, allowWide);
        int[] pixels = new int[STRIP * ROWS];
        glReadPixels(W/2, H/2 - ROWS/2, STRIP, ROWS, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new AssertionError("Pass " + mode + " GL error " + error);
        for (int pixel : pixels) if ((pixel >>> 24) != (BACKGROUND >>> 24))
            throw new AssertionError("Pass " + mode + " modified scene alpha");
        return pixels;
    }

    private void checkWide(int p) {
        uniform(p, "Wide");
        uniform(p, "WideEnabled");
        glBindFramebuffer(GL_FRAMEBUFFER, radiance);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
        glClearDepth(.9996);
        glClear(GL_DEPTH_BUFFER_BIT);
        glEnable(GL_SCISSOR_TEST);
        glScissor(0, 0, W/2, H);
        glClearColor(.24f, .72f, 2.6f, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        glDisable(GL_SCISSOR_TEST);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
        int[] narrow = strip(p, 2, false);
        int[] glow = strip(p, 2, true);
        int lit = 0, blue = 0;
        for (int i = 0; i < glow.length; i++) {
            int x = i % STRIP;
            if (x < 24 || x >= 36) continue;
            if (narrow[i] != BACKGROUND) throw new AssertionError("Wide layer not disabled at " + x);
            int gain = (glow[i] >> 16 & 255) - (BACKGROUND >> 16 & 255);
            if (gain > (glow[i] & 255) - (BACKGROUND & 255)) lit++;
            blue = Math.max(blue, gain);
        }
        if (lit == 0) throw new AssertionError("No blue halo at 24–35 px, peak gain " + blue);
        if (!Arrays.equals(narrow, strip(p, 2, false))) throw new AssertionError("Wide layer persisted when disabled");

        glBindFramebuffer(GL_FRAMEBUFFER, radiance);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
        glClearDepth(.994);
        glEnable(GL_SCISSOR_TEST);
        glScissor(W/2 + 4, 0, 1, H);
        glClear(GL_DEPTH_BUFFER_BIT);
        glScissor(W/2 + 24, H/2, 12, H - H/2);
        glClear(GL_DEPTH_BUFFER_BIT);
        glDisable(GL_SCISSOR_TEST);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
        int[] masked = strip(p, 2, true);
        int protectedPixels = 0, visible = 0;
        for (int i = 0; i < masked.length; i++) {
            int x = i % STRIP, y = i / STRIP;
            if (x == 4 || (x >= 24 && x < 36 && y >= ROWS/2)) {
                if (masked[i] != BACKGROUND)
                    throw new AssertionError("Halo crossed foreground at " + x + "," + y + " rgba=" + Integer.toHexString(masked[i]));
                protectedPixels++;
            } else if (x >= 24 && x < 36 && masked[i] != BACKGROUND) visible++;
        }
        if (visible == 0) throw new AssertionError("Occluder suppressed the open area");
        System.out.println("Wide " + WIDE_W + "x" + WIDE_H + " blue peak +" + blue + ", lit " + lit
                + ", foreground unchanged " + protectedPixels + ", adjacent lit " + visible);
        scene(false, false, false);
        for (int mode : new int[]{0, 3, 4, 2}) {
            for (int pixel : strip(p, mode, true)) if (pixel != BACKGROUND)
                throw new AssertionError("Stale halo on empty frame, pass " + mode);
        }
    }

    private void benchmark(int baseline, int candidate) {
        boolean baselineLights = glGetUniformLocation(baseline, "LightCount") >= 0;
        System.out.println("Baseline receiver lighting " + baselineLights);
        int[] programs = {baseline, candidate};
        int frames = 400;
        int[] queries = new int[frames * 2];
        glGenQueries(queries);
        for (String name : new String[]{"wall", "guide", "sky", "covered", "light-only"}) {
            boolean lightOnly = name.equals("light-only");
            // Only pre-lighting builds culled receivers with the model. In that case compare
            // the candidate's two equivalent paths. Otherwise feed both programs the same light.
            boolean compareBlur = lightOnly && !baselineLights;
            programs[0] = compareBlur ? candidate : baseline;
            for (int program : programs) {
                if (program == baseline && !baselineLights) continue;
                if (name.equals("guide")) light(program, 5, 0, 141, 0);
                else light(program, 4, 72, 84, 0);
            }
            scene(name.equals("sky"), name.equals("covered"), name.equals("wall"));
            // AB / BA alternation after warm-up. Defer readbacks until both sets have been submitted.
            for (int i = -240; i < frames; i++) for (int draw = 0; draw < 2; draw++) {
                int slot = (i & 1) ^ draw;
                glBindFramebuffer(GL_FRAMEBUFFER, output);
                glClearColor(.08f, .08f, .08f, 1);
                glClear(GL_COLOR_BUFFER_BIT);
                if (i >= 0) glBeginQuery(GL_TIME_ELAPSED, queries[slot * frames + i]);
                draw(programs[slot], lightOnly && (!compareBlur || slot == 1) ? 4 : 2);
                if (i >= 0) glEndQuery(GL_TIME_ELAPSED);
            }
            for (int slot = 0; slot < 2; slot++) {
                long[] ns = new long[frames];
                for (int i = 0; i < frames; i++) ns[i] = glGetQueryObjectui64(queries[slot * frames + i], GL_QUERY_RESULT);
                Arrays.sort(ns);
                if (ns[0] <= 0 || glGetError() != GL_NO_ERROR) throw new AssertionError("Invalid GPU timing");
                System.out.printf(Locale.ROOT, "%s %s n=%d p50=%.4f p95=%.4f ms%n", name,
                        slot == 0 ? (compareBlur ? "with-blur" : "baseline") : "candidate",
                        frames, ns[frames / 2 - 1] / 1e6, ns[frames * 95 / 100 - 1] / 1e6);
            }
        }
        glDeleteQueries(queries);
    }

    public static void main(String[] args) throws IOException {
        if (!glfwInit()) throw new IllegalStateException("GLFW unavailable");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(32, 32, "Millennium irradiance", 0, 0);
        try {
            if (window == 0) throw new IllegalStateException("GL 3.3 unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER) + " " + W + "x" + H);
            var probe = new MillenniumIrradianceOffscreen();
            int candidate = args.length > 1 ? jar(args[1]) : program(Path.of("src/main/resources", ROOT));
            probe.check(candidate);
            if (args.length > 0) probe.benchmark(jar(args[0]), candidate);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
