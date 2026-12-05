package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.loading.StellarResearchGpuProbe.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Uses the shipped shader, real ring transforms and an RGBA8 observation target on the active adapter. */
public final class StellarBackgroundGpuProbe {
    private static final int FRAMES = 96;
    private static final Path SHADERS = Path.of("src/main/resources/assets/gt_shanhai/shaders");
    private static final Path REPORT = Path.of("build/reports/stellar-background");

    private StellarBackgroundGpuProbe() {}

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(32, 32, "Stellar Background Probe", 0, 0);
        try {
            if (window == 0) throw new IllegalStateException("OpenGL 3.3 context unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            Files.createDirectories(REPORT);
            var report = new StringBuilder(glGetString(GL_RENDERER)).append(" / ").append(glGetString(GL_VERSION)).append('\n');
            report.append("case,pixels_w,pixels_h,frames,gpu_p50_ms,gpu_p95_ms,gpu_p99_ms,attachment_bytes\n");
            int vertex = compile(GL_VERTEX_SHADER, Files.readString(SHADERS.resolve("core/stellar_background.vsh")));
            String source = Files.readString(SHADERS.resolve("core/stellar_background.fsh"));
            for (String include : new String[]{"stellar_photosphere.glsl", "distant_stellar_field.glsl"}) {
                source = source.replace("#moj_import <gt_shanhai:" + include + ">",
                        Files.readString(SHADERS.resolve("include").resolve(include)));
            }
            int fragment = compile(GL_FRAGMENT_SHADER, source);
            int program = link(vertex, fragment);
            int vao = glGenVertexArrays();
            int vbo = glGenBuffers();
            try {
                glUseProgram(program);
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, vbo);
                glBufferData(GL_ARRAY_BUFFER, new float[]{0, 0, 0, 1, 1, 0, 1, 1}, GL_STATIC_DRAW);
                int uv = glGetAttribLocation(program, "UV0");
                glEnableVertexAttribArray(uv);
                glVertexAttribPointer(uv, 2, GL_FLOAT, false, 0, 0);
                for (int quality = 0; quality <= 4; quality++) probe(program, 1920, 1080, quality, "1080p-q" + quality, report);
                probe(program, 2560, 1440, 3, "1440p-high", report);
                probe(program, 3840, 2160, 4, "4k-ultra", report);
                probe(program, 3440, 1440, 3, "ultrawide-high", report);
                probe(program, 520, 920, 2, "narrow-medium", report);
            } finally {
                glDeleteBuffers(vbo);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
                glDeleteShader(vertex);
                glDeleteShader(fragment);
            }
            Files.writeString(REPORT.resolve("gpu.csv"), report);
            System.out.print(report);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void probe(int program, int viewportWidth, int viewportHeight, int quality, String name,
                              StringBuilder report) throws Exception {
        int pixelBudget = switch (quality) {
            case 4 -> 2_073_600;
            case 3 -> 1_296_000;
            case 2 -> 640_000;
            default -> 400_000;
        };
        double factor = Math.min(1, Math.sqrt(pixelBudget / (double) (viewportWidth * viewportHeight)));
        int width = (int) Math.round(viewportWidth * factor), height = (int) Math.round(viewportHeight * factor);
        int fbo = glGenFramebuffers();
        int storage = glGenTextures();
        int[] queries = new int[FRAMES];
        glGenQueries(queries);
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glBindTexture(GL_TEXTURE_2D, storage);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, storage, 0);
            require(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "RGBA8 target");
            glViewport(0, 0, width, height);
            glUniform4i(uniform(program, "Display"), quality, 31, 1, 0);
            set(program, "Theme", .75f, .33f, .85f, .80f);
            set(program, "Stellar", 1, .73f, .36f, .87f);
            set(program, "Readability", 2, 2, 2, 2);
            set(program, "Operations", .72f, .68f, .43f, 1);
            set(program, "Telemetry", .62f, .41f, 3, .12f);
            set(program, "Optics", 0, 0, 0, 0);
            set(program, "NodeOpening", 1048575, 1048575, 1048575, 1);
            set(program, "Failure", 0, 0, 0, 0);
            glUniform1i(uniform(program, "Interlock"), 0);
            set(program, "Collector", (float) StarLifterGeometry.collectorFaceRadius(), (float) StarLifterGeometry.collectorFaceAngle(0),
                    (float) (StarLifterGeometry.collectorFaceAngle(1) - StarLifterGeometry.collectorFaceAngle(0)),
                    StarLifterGeometry.COLLECTOR_COUNT);
            var camera = new Quaternionf().rotationX(.52f).rotateY(.24f);
            var u = new Matrix4f();
            var v = new Matrix4f();
            for (int i = 0; i < StarLifterGeometry.RINGS.size(); i++) {
                var ring = StarLifterGeometry.RINGS.get(i);
                var q = ring.orientation(165).premul(camera);
                var a = q.transform(new Vector3f(1, 0, 0));
                var b = q.transform(new Vector3f(0, 0, 1));
                u.setColumn(i, new Vector4f(a, (float) ring.radius()));
                v.setColumn(i, new Vector4f(b, (float) ring.width()));
            }
            glUniformMatrix4fv(uniform(program, "RingU"), false, u.get(new float[16]));
            glUniformMatrix4fv(uniform(program, "RingV"), false, v.get(new float[16]));
            float aspect = (float) viewportWidth / viewportHeight;
            for (int i = -16; i < FRAMES; i++) {
                set(program, "Scene", aspect, 2 + i * .02f, 1, 1);
                if (i >= 0) glBeginQuery(GL_TIME_ELAPSED, queries[i]);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                if (i >= 0) glEndQuery(GL_TIME_ELAPSED);
            }
            double[] times = Arrays.stream(queries).mapToDouble(q -> glGetQueryObjectui64(q, GL_QUERY_RESULT) / 1e6).sorted().toArray();
            report.append(String.format(Locale.ROOT, "%s,%d,%d,%d,%.4f,%.4f,%.4f,%d%n", name, width, height, FRAMES,
                    times[FRAMES / 2], times[(int) (FRAMES * .95)], times[FRAMES - 1], (long) width * height * 4));
            set(program, "Scene", aspect, 2, 1, 1);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
            var active = read(width, height);
            ImageIO.write(active, "png", REPORT.resolve(name + ".png").toFile());
            int centerX = Math.round((width - 1) * .75f);
            int centerY = Math.round((height - 1) * .33f);
            require(active.getRGB(0, 0) != 0xff000000, "non-black base");
            if (quality > 0) {
                int exposed = luma(active.getRGB(centerX, centerY));
                set(program, "Readability", .56f, .18f, .97f, .58f);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                int protectedLuma = luma(read(width, height).getRGB(centerX, centerY));
                require(exposed > protectedLuma * 2 && protectedLuma <= 42, "local luminance limit");
            }
            if (quality >= 3 && viewportWidth == 1920) {
                set(program, "Readability", 2, 2, 2, 2);
                glUniform1i(uniform(program, "Interlock"), 1 << 4);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                var fault = read(width, height);
                require(countChanges(active, fault, width / 2, width) > 2, "interlocked collector changes");
                require(countChanges(active, fault, 0, width / 2) == 0, "interlocked collector stays local");
            }
            if (quality == 4 && viewportWidth == 1920) boot(program, width, height);
            require(glGetError() == GL_NO_ERROR, "no OpenGL error for " + name);
        } finally {
            glDeleteQueries(queries);
            glDeleteTextures(storage);
            glDeleteFramebuffers(fbo);
        }
    }

    private static void boot(int program, int width, int height) throws Exception {
        set(program, "Theme", .69f, .42f, .93f, .79f);
        set(program, "Scene", (float) width / height, 1, .84f, 1);
        set(program, "Readability", .25f, .12f, .75f, .94f);
        glUniform1i(uniform(program, "Interlock"), 0);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        var baseline = read(width, height);
        glUniform4i(uniform(program, "Display"), 4,
                StellarBackgroundRenderer.ALL | StellarBackgroundRenderer.DISTANT_STARS, 1, 0);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        var boot = read(width, height);
        for (float[] star : new float[][]{{.18f, .26f}, {.21f, .74f}, {.87f, .24f}, {.90f, .76f}}) {
            int x = Math.round(width * star[0]), y = Math.round(height * star[1]);
            require(luma(boot.getRGB(x, y)) > luma(baseline.getRGB(x, y)) + 22, "boot photosphere " + x + "," + y);
        }
        require(boot.getRGB(width / 2, height / 2) == baseline.getRGB(width / 2, height / 2), "boot text area stays quiet");
        ImageIO.write(boot, "png", REPORT.resolve("boot-distant-stars.png").toFile());
    }

    private static int countChanges(BufferedImage a, BufferedImage b, int begin, int end) {
        int changes = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = begin; x < end; x++) if (a.getRGB(x, y) != b.getRGB(x, y)) changes++;
        }
        return changes;
    }

    private static int luma(int rgb) {
        return ((rgb >>> 16 & 255) * 54 + (rgb >>> 8 & 255) * 183 + (rgb & 255) * 19) / 256;
    }

    private static void set(int program, String name, float a, float b, float c, float d) {
        glUniform4f(uniform(program, name), a, b, c, d);
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
