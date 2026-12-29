package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.asteria.LoadingAsteriaFixture;
import com.dishanhai.gt_shanhai.client.renderer.preview.LoadingLifterFixture;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Runs the actual loading passes, materials and state clock. Timings exclude readback and image encoding. */
public final class StarHarvesterLoadingGpuProbe {
    private static final Path ROOT = Path.of("src/main/resources/assets/gt_shanhai");
    private static final Path REPORT = Path.of(System.getProperty("harvester.report", "build/reports/star-harvester-loading"));
    private static final String COMPOSITE = System.getProperty("harvester.composite", "");
    private static final int FRAMES = Integer.getInteger("harvester.frames", 100);
    private static final int SOAK_SECONDS = Integer.getInteger("harvester.soakSeconds", 0);
    private static float stressSink;

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW init failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long context = glfwCreateWindow(32, 32, "Star Harvester Loading Probe", 0, 0);
        if (context == 0) throw new IllegalStateException("No OpenGL 3.3 context");
        try {
            glfwMakeContextCurrent(context);
            GL.createCapabilities();
            RenderSystem.initRenderThread();
            run(args);
        } finally {
            glfwDestroyWindow(context);
            glfwTerminate();
        }
    }

    private static StarHarvesterPass createPass(LoadingLifterFixture fixture, WorldLoadingScene choice) {
        return new StarHarvesterPass(StarHarvesterLoadingGpuProbe::resource, choice, fixture.assets(), 0);
    }

    private static void run(String[] args) throws Exception {
        try (var fixture = new LoadingLifterFixture()) {
            Files.createDirectories(REPORT);
            try (var miner = new LoadingAsteriaFixture()) {
                verifyWorldSkies(fixture, miner.atlas());
            }
            verifyLifter(fixture);
            if (Arrays.asList(args).contains("--world-skies")) return;
            StringBuilder results = new StringBuilder();
            results.append(glGetString(GL_RENDERER)).append(" / ").append(glGetString(GL_VERSION)).append('\n');
            results.append("heapMiB=").append(Runtime.getRuntime().maxMemory() / (1024 * 1024)).append('\n');
            results.append("case,resolution,frames,gpuP50,gpuP95,gpuP99,submitP95,submitP99,frameP95,frameP99\n");
            int vramBefore = freeVram();
            try (var output = new Surface(); var theme = createPass(fixture, WorldLoadingScene.HARVESTER)) {
                for (var quality : StarHarvesterSettings.Quality.values()) {
                    var cfg = configuration(quality);
                    benchmark(results, output, theme, cfg, 1280, 720, quality.name(), false, false);
                }
                var cfg = configuration(StarHarvesterSettings.Quality.HIGH);
                cfg.set(StarHarvesterSettings.Control.DISTANCE, 235);
                cfg.set(StarHarvesterSettings.Control.ORBIT, 100);
                benchmark(results, output, theme, cfg, 1600, 900, "close", false, false);
                cfg = configuration(StarHarvesterSettings.Quality.MEDIUM);
                cfg.set(StarHarvesterSettings.Control.DISTANCE, 650);
                benchmark(results, output, theme, cfg, 720, 1280, "portraitFar", false, false);
                cfg = configuration(StarHarvesterSettings.Quality.HIGH);
                benchmark(results, output, theme, cfg, 2560, 1080, "ultrawide", false, false);
                try (var load = new GpuLoad()) {
                    benchmark(results, output, theme, cfg, 1920, 1080, "gpuLoad", false, true);
                    results.append("gpuLoadReservedMiB=").append(load.reservedMiB()).append('\n');
                }
                try (var load = new CpuLoad()) {
                    benchmark(results, output, theme, cfg, 1280, 720, "cpuLoad", true, false);
                }
                verifyStates(output, theme);
                verifyIntro(output, theme);
                if (SOAK_SECONDS > 0) soak(results, output, theme);
                if (freeVram() >= 0) results.append("freeVramKiBWhileResident=").append(freeVram()).append('\n');
            }
            verifyMillennium(fixture, results);
            verifyStaticMillennium(fixture);
            for (int i = 0; i < 10; i++) {
                try (var output = new Surface(); var theme = createPass(fixture, WorldLoadingScene.HARVESTER)) {
                    int width = 320 + 16 * i, height = 240 + 8 * i;
                    output.resize(width, height);
                    var cfg = configuration(StarHarvesterSettings.Quality.ADAPTIVE);
                    var motion = new StarHarvesterMotion();
                    motion.update(1, cfg, null, 0, 1, false, true, 0, 0);
                    glPixelStorei(GL_UNPACK_ROW_LENGTH, 64);
                    glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 96);
                    glPixelStorei(GL_UNPACK_SKIP_ROWS, 12);
                    try {
                        theme.draw(cfg, motion, 1, width, height, false, true, true, 1);
                        if (glGetInteger(GL_UNPACK_ROW_LENGTH) != 64 || glGetInteger(GL_UNPACK_IMAGE_HEIGHT) != 96
                                || glGetInteger(GL_UNPACK_SKIP_ROWS) != 12) {
                            throw new AssertionError("Star Harvester did not restore texture unpack state");
                        }
                        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Star Harvester GL upload error");
                    } finally {
                        glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
                        glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
                        glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
                    }
                    assertGlState(output.id, width, height);
                }
            }
            glFinish();
            results.append("GL_NVX_gpu_memory_info free KiB before=").append(vramBefore)
                    .append(" after=").append(freeVram()).append('\n');
            Files.writeString(REPORT.resolve("timings.csv"), results);
            System.out.print(results);
        }
    }

    private static InputStream resource(String name) throws IOException {
        if (name.startsWith(AsteriaSky.ROOT)) {
            var stream = StarHarvesterLoadingGpuProbe.class.getResourceAsStream("/assets/gt_shanhai/" + name);
            if (stream == null) throw new IOException("Missing packaged plate: " + name);
            return stream;
        }
        var path = !COMPOSITE.isEmpty() && name.equals("shaders/loading/star_harvester/composite.fsh")
                ? Path.of(COMPOSITE) : ROOT.resolve(name);
        return Files.newInputStream(path);
    }

    private static StarHarvesterSettings configuration(StarHarvesterSettings.Quality quality) {
        var cfg = new StarHarvesterSettings();
        cfg.quality = quality;
        cfg.intro = false;
        cfg.set(StarHarvesterSettings.Control.FPS, 120);
        return cfg;
    }

    private static void benchmark(StringBuilder results, Surface target, StarHarvesterPass theme,
                                  StarHarvesterSettings cfg, int width, int height, String name,
                                  boolean cpuPressure, boolean gpuPressure) throws Exception {
        target.resize(width, height);
        var motion = new StarHarvesterMotion();
        var gpu = new double[FRAMES];
        var cpu = new double[FRAMES];
        var frame = new double[FRAMES];
        long clock = System.nanoTime();
        int timer = glGenQueries();
        try {
            for (int i = -24; i < FRAMES; i++) {
                clock += gpuPressure ? 102_000_000 : cpuPressure ? 34_000_000 : 16_666_667;
                motion.update(clock, cfg, null, 0, 1, true, false, .42f, -.38f);
                long start = System.nanoTime();
                glBeginQuery(GL_TIME_ELAPSED, timer);
                int draws = gpuPressure ? 3 : 1;
                for (int draw = 0; draw < draws; draw++) {
                    // Force three complete renders into the same target to raise load reproducibly.
                    theme.draw(cfg, motion, clock + draw * 34_000_000L, width, height, true, false, false, 1);
                }
                glEndQuery(GL_TIME_ELAPSED);
                long submitted = System.nanoTime();
                long gpuTime = glGetQueryObjectui64(timer, GL_QUERY_RESULT);
                if (i >= 0) {
                    gpu[i] = gpuTime * 1e-6;
                    cpu[i] = (submitted - start) * 1e-6;
                    frame[i] = (System.nanoTime() - start) * 1e-6;
                }
            }
        } finally {
            glDeleteQueries(timer);
        }
        assertGlState(target.id, width, height);
        BufferedImage image = capture(width, height);
        if (image.getRGB(width / 2, height / 2) == image.getRGB(1, 1)) throw new AssertionError("Uniform output: " + name);
        ImageIO.write(image, "PNG", REPORT.resolve(name + ".png").toFile());
        results.append(String.format(Locale.ROOT, "%s,%dx%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f%n",
                name, width, height, FRAMES, pct(gpu, .5), pct(gpu, .95), pct(gpu, .99),
                pct(cpu, .95), pct(cpu, .99), pct(frame, .95), pct(frame, .99)));
    }

    private static void verifyWorldSkies(LoadingLifterFixture fixture, int atlas) throws Exception {
        var cfg = configuration(StarHarvesterSettings.Quality.LOW);
        cfg.setLayer(StarHarvesterSettings.Layer.POST, 0);
        var frame = new ShanhaiLoadingState.Frame(true, 0, 1, java.util.List.of());
        // These models supply standalone fixtures. The other three use Forge's model and shader reloads.
        for (var model : new WorldLoadingScene.Model[]{
                WorldLoadingScene.Model.HARVESTER, WorldLoadingScene.Model.MILLENNIUM, WorldLoadingScene.Model.ASTERIA}) {
            var seen = new java.util.HashSet<Integer>();
            for (int id : new int[]{0, 1, 3, WorldLoadingScene.UNIVERSE, WorldLoadingScene.EDITORIAL, WorldLoadingScene.ASTERIA}) {
                int variants = switch (id) {
                    case WorldLoadingScene.UNIVERSE -> WorldLoadingScene.SKIES;
                    case WorldLoadingScene.EDITORIAL -> WorldLoadingScene.EDITORIAL_SKIES;
                    case WorldLoadingScene.ASTERIA -> AsteriaSky.VIEWS.size();
                    default -> 0;
                };
                for (int k = 0; k < Math.max(1, variants); k++) {
                    var choice = new WorldLoadingScene(model, id, variants == 0 ? -1 : k,
                            id == WorldLoadingScene.UNIVERSE ? 31824 : 0);
                    String name = model.name().toLowerCase(Locale.ROOT) + "-" + id + "-" + k;
                    var motion = new StarHarvesterMotion();
                    if (choice.harvester() && id == WorldLoadingScene.EDITORIAL) motion.tier = k + 1;
                    motion.updateWorld(1, cfg, frame, true, true, 0, 0);
                    try (var target = new Surface();
                         var pass = new StarHarvesterPass(StarHarvesterLoadingGpuProbe::resource, choice, fixture.assets(), atlas)) {
                        int[] first = null;
                        for (int width : new int[]{960, 640, 960}) {
                            target.resize(width, 540);
                            pass.layout(width / 2, 270);
                            pass.draw(cfg, motion, 1, width, 540, true, true, false, 1);
                            assertGlState(target.id, width, 540);
                            if (pass.sceneChoice != choice) throw new AssertionError("Scene replaced on resize");
                            if (width != 960) continue;
                            var image = capture(width, 540);
                            int[] sample = image.getRGB(12, 12, 925, 60, null, 0, 925);
                            if (first == null) {
                                if (!seen.add(Arrays.hashCode(sample))) throw new AssertionError("Repeated " + name);
                                ImageIO.write(image, "PNG", REPORT.resolve("sky-" + name + ".png").toFile());
                                first = sample;
                            } else if (!Arrays.equals(first, sample)) throw new AssertionError("Resize changed " + name);
                        }
                        if (id == WorldLoadingScene.EDITORIAL || id == WorldLoadingScene.ASTERIA) {
                            // Measure the upper left sky away from the device, with bloom off.
                            long now = 1;
                            for (int step = 0; step < 3; step++) {
                                now += 2_000_000_000L;
                                boolean still = step == 0;
                                motion.updateWorld(now, cfg, frame, true, still, 0, 0);
                                pass.draw(cfg, motion, now, 960, 540, true, still, false, 1);
                                assertGlState(target.id, 960, 540);
                                int[] region = capture(960, 540).getRGB(12, 12, 925, 60, null, 0, 925);
                                if (still && !Arrays.equals(first, region)) throw new AssertionError("Reduced motion moved " + name);
                                if (step == 2) {
                                    int changed = 0;
                                    for (int y = 0; y < 60; y++) for (int x = 0; x < 340; x++) {
                                        int i = 925 * y + x;
                                        if (region[i] != first[i]) changed++;
                                    }
                                    if (changed < 340) throw new AssertionError("Static sky " + name);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void verifyLifter(LoadingLifterFixture fixture) throws Exception {
        var cfg = configuration(StarHarvesterSettings.Quality.HIGH);
        cfg.setLayer(StarHarvesterSettings.Layer.POST, 0);
        cfg.setLayer(StarHarvesterSettings.Layer.STRUCTURE, 0);
        var motion = new StarHarvesterMotion();
        motion.update(1, cfg, null, 0, 1, true, true, 0, 0);
        try (var output = new Surface(); var pass = createPass(fixture, WorldLoadingScene.HARVESTER)) {
            output.resize(960, 540);
            int[] previous = null;
            // The linear photosphere still needs a display transfer with optional post effects off.
            for (int stage : new int[]{-1, 1, 4}) {
                motion.spectrum = stage;
                pass.draw(cfg, motion, (stage + 2L) * 1_000_000_000, 960, 540, true, true, false, 1);
                assertGlState(output.id, 960, 540);
                int[] core = capture(960, 540).getRGB(624, 260, 20, 20, null, 0, 20);
                if (Arrays.stream(core).distinct().count() < 8 || Arrays.equals(previous, core))
                    throw new AssertionError("Missing photosphere detail or stale spectrum " + stage);
                previous = core;
            }
        }
    }

    private static void verifyMillennium(LoadingLifterFixture fixture, StringBuilder results) throws Exception {
        int width = 1920, height = 1080;
        var cfg = configuration(StarHarvesterSettings.Quality.ADAPTIVE);
        var frame = new ShanhaiLoadingState.Frame(true, 0, 1, java.util.List.of());
        var clouds = new java.util.HashSet<Integer>();
        for (int sky = 0; sky <= WorldLoadingScene.SKIES; sky++) {
            // Last case repeats the first composition with a different seed.
            var choice = new WorldLoadingScene(WorldLoadingScene.Model.MILLENNIUM, WorldLoadingScene.UNIVERSE,
                    sky % WorldLoadingScene.SKIES, sky == 4 ? 19392 : 31824);
            try (var target = new Surface();
                 var pass = createPass(fixture, choice)) {
                var motion = new StarHarvesterMotion();
                target.resize(width, height);
                pass.layout(width / 2, height / 2);
                long now = 1;
                motion.updateWorld(now, cfg, frame, true, true, 0, 0);
                glPixelStorei(GL_UNPACK_ROW_LENGTH, 128);
                glPixelStorei(GL_UNPACK_SKIP_ROWS, 2);
                try {
                    pass.draw(cfg, motion, now, width, height, true, true, false, 1);
                    if (glGetInteger(GL_UNPACK_ROW_LENGTH) != 128 || glGetInteger(GL_UNPACK_SKIP_ROWS) != 2)
                        throw new AssertionError("Loading texture upload changed the unpack state");
                } finally {
                    glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
                    glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
                }
                assertGlState(target.id, width, height);
                var initial = capture(width, height);
                ImageIO.write(initial, "PNG", REPORT.resolve("millennium-" + sky + ".png").toFile());
                var patch = initial.getRGB(30, 20, 1400, 104, null, 0, 1400);
                if (!clouds.add(Arrays.hashCode(patch))) throw new AssertionError("Repeated sky " + sky);
                now += 3_000_000_000L;
                motion.updateWorld(now, cfg, frame, true, true, 0, 0);
                pass.draw(cfg, motion, now, width, height, true, true, false, 1);
                int[] initialPixels = initial.getRGB(0, 0, width, height, null, 0, width);
                if (!Arrays.equals(initialPixels, capture(width, height).getRGB(0, 0, width, height, null, 0, width)))
                    throw new AssertionError("Reduced motion advanced in scene " + sky);
                for (int step = 0; step < 4; step++) {
                    now += 4_000_000_000L;
                    motion.updateWorld(now, cfg, frame, true, false, 0, 0);
                    pass.draw(cfg, motion, now, width, height, true, false, false, 1);
                    assertGlState(target.id, width, height);
                    if (sky == 0) ImageIO.write(capture(width, height), "PNG",
                            REPORT.resolve("millennium-motion-" + step + ".png").toFile());
                }
                if (Arrays.equals(initial.getRGB(1100, 220, 500, 500, null, 0, 500),
                        capture(width, height).getRGB(1100, 220, 500, 500, null, 0, 500)))
                    throw new AssertionError("World scene is not moving");
                if (sky == 0) {
                    benchmark(results, target, pass, cfg, width, height, "millennium-full", false, false);
                    pass.layout(640, 360);
                    benchmark(results, target, pass, cfg, 1280, 720, "millennium-normal", false, false);
                    pass.layout(360, 640);
                    benchmark(results, target, pass, cfg, 720, 1280, "millennium-narrow", false, false);
                    pass.layout(1280, 540);
                    benchmark(results, target, pass, cfg, 2560, 1080, "millennium-wide", false, false);
                }
            }
        }
    }

    // A progress change still redraws the UI. The frozen 3D scene needs only its composite triangle.
    private static void verifyStaticMillennium(LoadingLifterFixture fixture) throws Exception {
        int width = 800, height = 450;
        var cfg = configuration(StarHarvesterSettings.Quality.LOW);
        cfg.set(StarHarvesterSettings.Control.BLOOM, 0);
        cfg.setLayer(StarHarvesterSettings.Layer.SPACE, 0);
        var motion = new StarHarvesterMotion();
        var state = new ShanhaiLoadingState();
        state.begin(0);
        try (var output = new Surface();
             var pass = createPass(fixture, new WorldLoadingScene(WorldLoadingScene.Model.MILLENNIUM, WorldLoadingScene.UNIVERSE, 2, 71))) {
            output.resize(width, height);
            pass.layout(width, height);
            motion.updateWorld(1, cfg, state.snapshot(0, true), true, true, 0, 0);
            pass.draw(cfg, motion, 1, width, height, true, true, false, 1);
            assertGlState(output.id, width, height);
            state.phase(ShanhaiLoadingState.Phase.FINALIZING);
            long now = 1_000_000_001L;
            motion.updateWorld(now, cfg, state.snapshot(1000, true), true, true, 1, 1);
            int query = glGenQueries();
            try {
                glBeginQuery(GL_PRIMITIVES_GENERATED, query);
                pass.draw(cfg, motion, now, width, height, true, true, false, 1);
                glEndQuery(GL_PRIMITIVES_GENERATED);
                if (glGetQueryObjecti(query, GL_QUERY_RESULT) != 1)
                    throw new AssertionError("A progress change rebuilt the frozen megastructure");
            } finally {
                glDeleteQueries(query);
            }
            assertGlState(output.id, width, height);
        }
    }

    private static void verifyStates(Surface target, StarHarvesterPass theme) throws Exception {
        final int width = 640, height = 480;
        target.resize(width, height);
        var config = configuration(StarHarvesterSettings.Quality.MEDIUM);
        config.source = StarHarvesterSettings.Source.LIVE;
        var motion = new StarHarvesterMotion();
        long now = System.nanoTime();
        for (var state : StarHarvesterMotion.State.values()) {
            for (int i = 0; i < 12; i++) {
                now += 100_000_000;
                motion.update(now, config, state, .9f, .8f, true, false, 0, 0);
                theme.draw(config, motion, now, width, height, true, false, false, 1);
            }
            ImageIO.write(capture(width, height), "PNG", REPORT.resolve("state-" + state + ".png").toFile());
        }
        for (var layer : StarHarvesterSettings.Layer.values()) {
            var variant = config.copy();
            variant.setLayer(layer, 0);
            now += 100_000_000;
            theme.draw(variant, motion, now, width, height, false, true, true, 1);
            assertGlState(target.id, width, height);
        }
        theme.draw(config, motion, now + 300_000_000, width, height, true, false, false, 1);
        assertGlState(target.id, width, height);
    }

    private static void verifyIntro(Surface target, StarHarvesterPass theme) throws Exception {
        int width = 800, height = 450;
        target.resize(width, height);
        var cfg = configuration(StarHarvesterSettings.Quality.HIGH);
        cfg.intro = true;
        var motion = new StarHarvesterMotion();
        long now = System.nanoTime();
        for (int i = 0; i <= 100; i++) {
            now += 100_000_000;
            motion.updateAnnouncement(now, cfg, true, false, 0, 0);
            theme.draw(cfg, motion, now, width, height, true, false, false, 1);
            if (i % 20 == 0) {
                ImageIO.write(capture(width, height), "PNG", REPORT.resolve("boot-" + i / 10 + ".png").toFile());
            }
        }
        assertGlState(target.id, width, height);
    }

    private static void soak(StringBuilder results, Surface output, StarHarvesterPass theme) throws Exception {
        int width = 1280, height = 720;
        output.resize(width, height);
        var config = configuration(StarHarvesterSettings.Quality.ADAPTIVE);
        config.set(StarHarvesterSettings.Control.FPS, 36);
        var motion = new StarHarvesterMotion();
        long now = System.nanoTime();
        motion.update(now, config, null, 0, 1, true, false, 0, 0);
        theme.draw(config, motion, now, width, height, true, false, true, 1);
        glFinish();
        int startVram = freeVram(), frames = 0;
        long deadline = System.nanoTime() + SOAK_SECONDS * 1_000_000_000L;
        while ((now = System.nanoTime()) < deadline) {
            motion.update(now, config, null, 0, 1, true, false, 0, 0);
            theme.draw(config, motion, now, width, height, true, false, true, 1);
            frames++;
            Thread.sleep(14);
        }
        glFinish();
        assertGlState(output.id, width, height);
        results.append("soakSeconds=").append(SOAK_SECONDS).append(" displayFrames=").append(frames)
                .append(" freeVramKiBBefore=").append(startVram).append(" after=").append(freeVram()).append('\n');
    }

    private static void assertGlState(int output, int width, int height) {
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new AssertionError("OpenGL error 0x" + Integer.toHexString(error));
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        if (glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != output || glGetInteger(GL_READ_FRAMEBUFFER_BINDING) != output
                || !Arrays.equals(viewport, new int[]{0, 0, width, height}) || glIsEnabled(GL_MULTISAMPLE)
                || glIsEnabled(GL_BLEND) || !glIsEnabled(GL_DEPTH_TEST) || !glGetBoolean(GL_DEPTH_WRITEMASK)) {
            throw new AssertionError("OpenGL state was not restored");
        }
    }

    private static BufferedImage capture(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var bytes = MemoryUtil.memAlloc(width * height * 4);
        try {
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, bytes);
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int p = (y * width + x) * 4;
                image.setRGB(x, height - y - 1, ((bytes.get(p) & 255) << 16) |
                        ((bytes.get(p + 1) & 255) << 8) | (bytes.get(p + 2) & 255));
            }
            return image;
        } finally {
            MemoryUtil.memFree(bytes);
        }
    }

    private static int freeVram() {
        return GL.getCapabilities().GL_NVX_gpu_memory_info ? glGetInteger(0x9049) : -1;
    }

    private static double pct(double[] data, double fraction) {
        Arrays.sort(data);
        return data[(int) Math.ceil(data.length * fraction) - 1];
    }

    private static final class Surface implements AutoCloseable {
        final int id = glGenFramebuffers(), texture = glGenTextures();

        void resize(int width, int height) {
            glBindFramebuffer(GL_FRAMEBUFFER, id);
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Incomplete output");
            glViewport(0, 0, width, height);
            glEnable(GL_DEPTH_TEST);
            glDisable(GL_BLEND);
            glDisable(GL_MULTISAMPLE);
            glDepthMask(true);
        }

        @Override public void close() {
            glDeleteFramebuffers(id);
            glDeleteTextures(texture);
        }
    }

    private static final class CpuLoad implements AutoCloseable {
        private final AtomicBoolean active = new AtomicBoolean(true);
        private final Thread[] workers = new Thread[Math.max(1, Runtime.getRuntime().availableProcessors() - 1)];
        CpuLoad() {
            for (int i = 0; i < workers.length; i++) {
                workers[i] = Thread.ofPlatform().daemon().start(() -> {
                    float state = 1;
                    while (active.get()) {
                        for (int j = 0; j < 1000; j++) state = (float) Math.sin(state + j);
                        stressSink = state;
                    }
                });
            }
        }
        @Override public void close() throws InterruptedException {
            active.set(false);
            for (Thread worker : workers) worker.join();
        }
    }

    private static final class GpuLoad implements AutoCloseable {
        private final Surface[] slabs = new Surface[Math.clamp(freeVram() / (6 * 64 * 1024), 1, 6)];

        GpuLoad() {
            for (int i = 0; i < slabs.length; i++) {
                slabs[i] = new Surface();
                slabs[i].resize(4096, 4096);
                glClearBufferfv(GL_COLOR, 0, new float[]{.1f * i, .2f, .3f, 1});
            }
            glFinish();
        }

        int reservedMiB() { return slabs.length * 64; }

        @Override public void close() {
            for (Surface slab : slabs) slab.close();
        }
    }
}
