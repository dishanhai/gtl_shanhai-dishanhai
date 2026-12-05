package com.dishanhai.gt_shanhai.client.loading;

import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.loading.StellarResearchGpuProbe.percentile;
import static com.dishanhai.gt_shanhai.client.loading.StellarResearchGpuProbe.read;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Runs the production pass, including tessellation and depth, in a hidden OpenGL context. */
public final class BrandLoadingGpuProbe {
    private static final int FRAMES = 300;
    private static final Path REPORT = Path.of("build/reports/brand-loading-v3");
    private record Case(String name, int width, int height, int scale, BrandMotion.Quality quality) {}

    public static void main(String[] args) throws Exception {
        var game = REPORT.resolve("probe-game").toAbsolutePath();
        var preferences = game.resolve("config/gt_shanhai/client/loading_animation.json");
        Files.createDirectories(preferences.getParent());
        Files.writeString(preferences, "{\"profiling\":false,\"sampling\":false}");
        FMLPaths.loadAbsolutePaths(game);
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(32, 32, "Universal Genesis GPU probe", 0, 0);
        try {
            if (window == 0) throw new IllegalStateException("OpenGL 3.3 context unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            long prepared = System.nanoTime();
            GenesisPass.prepare(Runnable::run);
            double preparation = msSince(prepared);
            var report = new StringBuilder(glGetString(GL_RENDERER)).append(" / ").append(glGetString(GL_VERSION))
                    .append(String.format(Locale.ROOT, "%nclasspath preparation and SVG tessellation %.3f ms", preparation))
                    .append("\ncase,frames,cpu_p50_ms,cpu_p95_ms,cpu_p99_ms,gpu_p50_ms,gpu_p95_ms,gpu_p99_ms,first_submit_ms\n");
            for (var run : new Case[]{
                    new Case("1080p-standard", 1920, 1080, 3, BrandMotion.Quality.STANDARD),
                    new Case("1440p-full", 2560, 1440, 2, BrandMotion.Quality.FULL),
                    new Case("2160p-standard", 3840, 2160, 4, BrandMotion.Quality.STANDARD),
                    new Case("720p", 1280, 720, 2, BrandMotion.Quality.STANDARD),
                    new Case("21x9", 2560, 1080, 1, BrandMotion.Quality.STANDARD),
                    new Case("32x9", 3840, 1080, 3, BrandMotion.Quality.STANDARD),
                    new Case("16x10", 1920, 1200, 4, BrandMotion.Quality.STANDARD),
                    new Case("portrait-low", 900, 1440, 3, BrandMotion.Quality.LOW),
                    new Case("small-reduced", 640, 360, 1, BrandMotion.Quality.REDUCED)}) {
                measure(run, report);
            }
            GenesisPass.release();
            Files.writeString(REPORT.resolve("gpu.csv"), report);
            System.out.print(report);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void measure(Case run, StringBuilder report) throws Exception {
        int framebuffer = glGenFramebuffers(), texture = glGenTextures();
        int callerGlow = glGenTextures(), callerField = glGenTextures();
        int[] queries = new int[FRAMES];
        glGenQueries(queries);
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, run.width, run.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError(run.name);
            glViewport(0, 0, run.width, run.height);
            int width = run.width / run.scale, height = run.height / run.scale;
            var layout = ShanhaiLoadingLayout.genesis(width, height);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D_ARRAY, callerField);
            glActiveTexture(GL_TEXTURE2);
            glBindTexture(GL_TEXTURE_2D, callerGlow);
            long started = System.nanoTime();
            draw(run, width, height, layout, 1, 0, 0);
            if (glGetInteger(GL_ACTIVE_TEXTURE) != GL_TEXTURE2 || glGetInteger(GL_TEXTURE_BINDING_2D) != callerGlow) {
                throw new AssertionError("Genesis glow did not restore the caller texture binding: " + run.name);
            }
            glActiveTexture(GL_TEXTURE1);
            if (glGetInteger(GL_TEXTURE_BINDING_2D_ARRAY) != callerField) {
                throw new AssertionError("Genesis material field did not restore the caller texture binding: " + run.name);
            }
            glActiveTexture(GL_TEXTURE0);
            if (!GenesisPass.hasMark()) throw new AssertionError("Official vector mark unavailable");
            double first = msSince(started);
            double[] cpu = new double[FRAMES], gpu = new double[FRAMES];
            for (int i = -16; i < FRAMES; i++) {
                started = System.nanoTime();
                if (i >= 0) glBeginQuery(GL_TIME_ELAPSED, queries[i]);
                draw(run, width, height, layout, 1, 0, i / 60d);
                if (i >= 0) {
                    glEndQuery(GL_TIME_ELAPSED);
                    cpu[i] = msSince(started);
                }
            }
            for (int i = 0; i < FRAMES; i++) gpu[i] = glGetQueryObjectui64(queries[i], GL_QUERY_RESULT) / 1e6;
            Arrays.sort(cpu);
            Arrays.sort(gpu);
            report.append(String.format(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f%n",
                    run.name, FRAMES, percentile(cpu, .50), percentile(cpu, .95), percentile(cpu, .99),
                    percentile(gpu, .50), percentile(gpu, .95), percentile(gpu, .99), first));
            draw(run, width, height, layout, 1, 0, 3600.35);
            var stable = read(run.width, run.height);
            ImageIO.write(stable, "png", REPORT.resolve(run.name + ".png").toFile());
            draw(run, width, height, layout, 1, 1, 3600.35);
            var contracted = read(run.width, run.height);
            int top = layout.stageTop() * run.scale, bottom = layout.stageBottom() * run.scale;
            boolean changed = false;
            for (int y = top; y < bottom; y++) {
                for (int x = 0; x < run.width; x++) {
                    if (stable.getRGB(x, y) == contracted.getRGB(x, y)) continue;
                    changed = true;
                }
            }
            if (changed == (run.quality == BrandMotion.Quality.REDUCED)) {
                throw new AssertionError("Unexpected stage motion: " + run.name);
            }
            if (run.name.equals("1080p-standard")) {
                var stages = BrandMotion.Stage.values();
                for (int i = 0; i <= BrandMotion.Stage.STABLE_INITIALIZATION.ordinal(); i++) {
                    float end = i + 1 < stages.length ? stages[i + 1].getStart() : 1;
                    draw(run, width, height, layout, (stages[i].getStart() + end) * .5f, 0, i / 3d);
                    ImageIO.write(read(run.width, run.height), "png", REPORT.resolve(stages[i].getLabel() + ".png").toFile());
                }
            }
            if (glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != framebuffer
                    || glGetError() != GL_NO_ERROR) throw new AssertionError("GL state error in " + run.name);
        } finally {
            glDeleteQueries(queries);
            glDeleteTextures(texture);
            glDeleteTextures(callerGlow);
            glDeleteTextures(callerField);
            glDeleteFramebuffers(framebuffer);
        }
    }

    private static void draw(Case run, int width, int height, ShanhaiLoadingLayout.Genesis layout,
                             float stage, float exit, double time) {
        boolean still = run.quality == BrandMotion.Quality.REDUCED;
        GenesisPass.draw(layout, width, height, stage, exit, .64f, 1, still ? 0 : time, still, false, run.quality);
    }

    private static double msSince(long started) { return (System.nanoTime() - started) / 1e6; }
}
