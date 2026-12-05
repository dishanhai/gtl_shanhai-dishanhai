import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.lwjgl.opengl.GL;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.opengl.GL33C.GL_TIME_ELAPSED;
import static org.lwjgl.opengl.GL33C.glGetQueryObjectui64;
import static org.lwjgl.system.MemoryUtil.*;

/** Hidden OpenGL capture, using the same GLSL and texture formats as the Forge startup paths. */
class GenesisEmblemProbe implements AutoCloseable {
    private static final String[] VIEWS = {"final", "geometry", "negative-space", "density", "facets",
            "energy", "fibers", "diamonds", "core", "dust", "constellation", "before-bloom", "bloom"};
    private static final int VIDEO_WIDTH = 1280, VIDEO_HEIGHT = 800;
    private final int screen, vao, color, frame, field, glow, glowFrame;
    private final int[] queries = new int[3];
    private final boolean legacy;
    private int width, height, glowWidth, glowHeight;

    GenesisEmblemProbe(ZipFile jar, Path dev) throws IOException {
        String vertex = source(jar, "screen.vsh");
        String fragment = source(jar, "screen.fsh");
        if (dev != null) {
            String palette = fragment.substring(0, fragment.indexOf("#line 2"));
            String raw = Files.readString(dev.resolve("screen.fsh"));
            String emblem = Files.readString(dev.resolve("emblem.glsl"));
            fragment = palette + raw.substring(raw.indexOf('\n') + 1).replace("// @emblem@", emblem);
        }
        legacy = fragment.contains("usampler2D FireVectors");
        screen = link(vertex, fragment);
        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        glUseProgram(screen);
        glGenQueries(queries);
        color = glGenTextures();
        frame = glGenFramebuffers();
        glow = glGenTextures();
        glowFrame = glGenFramebuffers();

        field = glGenTextures();
        glActiveTexture(GL_TEXTURE1);
        int fieldTarget = legacy ? GL_TEXTURE_2D : GL_TEXTURE_2D_ARRAY;
        glBindTexture(fieldTarget, field);
        byte[] bytes = dev == null ? asset(jar, legacy ? "fire-mesh.bin" : "fire-field.bin")
                : Files.readAllBytes(dev.resolve("fire-field.bin"));
        ByteBuffer data = memAlloc(bytes.length);
        try {
            data.put(bytes).flip();
            glTexParameteri(fieldTarget, GL_TEXTURE_MIN_FILTER, legacy ? GL_NEAREST : GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(fieldTarget, GL_TEXTURE_MAG_FILTER, legacy ? GL_NEAREST : GL_LINEAR);
            if (legacy) {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32UI, 256, bytes.length / 4096, 0,
                        GL_RGBA_INTEGER, GL_UNSIGNED_INT, data);
            } else {
                glTexParameteri(fieldTarget, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(fieldTarget, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexParameteri(fieldTarget, GL_TEXTURE_MAX_LEVEL, 5);
                glTexImage3D(fieldTarget, 0, GL_RGBA8, 1280, 720, 3, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
                glGenerateMipmap(fieldTarget);
            }
        } finally {
            memFree(data);
        }
        glUniform1i(u(legacy ? "FireVectors" : "FireField"), 1);
        glUniform1i(u("FireGlow"), 2);
        glUniform1f(u("GaugeTime"), -1);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        boolean nvx = GL.getCapabilities().GL_NVX_gpu_memory_info;
        System.out.printf("driver=%s | %s%nfield-allocation-bytes=%d%n", glGetString(GL_RENDERER), glGetString(GL_VERSION), bytes.length);
        if (nvx) System.out.printf("system-device-memory-free-kib=%d%n", glGetInteger(0x9049));
    }

    private void resize(int w, int h) {
        if (width == w && height == h) return;
        width = w;
        height = h;
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, color);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
        attach(frame, color);
        glBindTexture(GL_TEXTURE_2D, 0);
        boolean landscape = w >= 640 && w >= 1.4 * h;
        glUniform1i(u("ReferenceLayout"), landscape ? 1 : 0);
        glUniform4f(u("Frame"), 0, 0, w, h);
        glUniform3f(u("Focus"), (landscape ? .265f : .50f) * w, .635f * h, Math.min(w * .62f, h * .35f));
    }

    private static void attach(int target, int texture) {
        glBindFramebuffer(GL_FRAMEBUFFER, target);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete probe framebuffer " + target);
        }
    }

    private void render(int quality, float time, boolean animate, boolean bloom, int view, boolean measure) {
        glUniform4f(u("Motion"), animate || !legacy ? time : 0, 1, 1, Math.max(0, quality));
        glUniform1f(u("FireAnimation"), animate ? 1 : 0);
        glUniform4f(u("Effects"), 1, 1, 1, 0);
        glUniform1i(u("FireView"), view);
        if (bloom && !legacy) {
            int divisor = quality < 0 ? 2 : quality == 3 ? 6 : 4;
            int w = (width + divisor - 1) / divisor, h = (height + divisor - 1) / divisor;
            glActiveTexture(GL_TEXTURE2);
            if (w != glowWidth || h != glowHeight) {
                glBindTexture(GL_TEXTURE_2D, glow);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_R11F_G11F_B10F, w, h, 0, GL_RGB, GL_FLOAT, 0L);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 4);
                attach(glowFrame, glow);
                glowWidth = w;
                glowHeight = h;
            }
            glBindFramebuffer(GL_FRAMEBUFFER, glowFrame);
            glBindTexture(GL_TEXTURE_2D, 0);
            glViewport(0, 0, w, h);
            glUniform1i(u("FireEmission"), 1);
            glUniform2f(u("FireGlowSize"), w, h);
            if (measure) glBeginQuery(GL_TIME_ELAPSED, queries[0]);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            if (measure) glEndQuery(GL_TIME_ELAPSED);
            glUniform1i(u("FireEmission"), 0);
            glBindFramebuffer(GL_FRAMEBUFFER, frame);
            glBindTexture(GL_TEXTURE_2D, glow);
            if (measure) glBeginQuery(GL_TIME_ELAPSED, queries[1]);
            glGenerateMipmap(GL_TEXTURE_2D);
            if (measure) glEndQuery(GL_TIME_ELAPSED);
            glActiveTexture(GL_TEXTURE0);
        } else {
            glUniform2f(u("FireGlowSize"), 0, 0);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, frame);
        glViewport(0, 0, width, height);
        if (measure) glBeginQuery(GL_TIME_ELAPSED, queries[2]);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        if (measure) glEndQuery(GL_TIME_ELAPSED);
    }

    private void profile(Path output, String name, int quality, boolean bloom, int frames, double seconds) throws IOException {
        for (int i = 0; i < 120; i++) render(quality, i / 60f, true, bloom, 0, false);
        glFinish();
        long start = System.nanoTime();
        int sample = 0;
        try (var csv = Files.newBufferedWriter(output.resolve(name + ".csv"))) {
            csv.write("frame,emission_ms,mipmap_ms,composition_ms,total_gpu_ms,offscreen_wall_ms\n");
            do {
                long begin = System.nanoTime();
                render(quality, (begin - start) * 1e-9f, true, bloom, 0, true);
                double emission = bloom ? glGetQueryObjectui64(queries[0], GL_QUERY_RESULT) * 1e-6 : 0;
                double mipmap = bloom ? glGetQueryObjectui64(queries[1], GL_QUERY_RESULT) * 1e-6 : 0;
                double composition = glGetQueryObjectui64(queries[2], GL_QUERY_RESULT) * 1e-6;
                double wall = (System.nanoTime() - begin) * 1e-6;
                csv.write(String.format(Locale.ROOT, "%d,%.5f,%.5f,%.5f,%.5f,%.5f%n",
                        sample, emission, mipmap, composition, emission + mipmap + composition, wall));
                if ((sample++ & 255) == 0) check(name);
            } while (sample < frames || System.nanoTime() - start < seconds * 1e9);
        }
        System.out.printf("%s samples=%d elapsed=%.2fs target=%dx%d bloom=%dx%d%n",
                name, sample, (System.nanoTime() - start) * 1e-9, width, height, bloom ? glowWidth : 0, bloom ? glowHeight : 0);
        if (GL.getCapabilities().GL_NVX_gpu_memory_info) {
            System.out.printf("system-device-memory-free-kib=%d%n", glGetInteger(0x9049));
        }
    }

    private ByteBuffer read(ByteBuffer pixels) {
        pixels.clear();
        glReadPixels(0, 0, width, height, GL_RGB, GL_UNSIGNED_BYTE, pixels);
        return pixels;
    }

    private byte[] read() {
        var pixels = memAlloc(width * height * 3);
        try {
            byte[] result = new byte[pixels.capacity()];
            read(pixels).get(result);
            return result;
        } finally {
            memFree(pixels);
        }
    }

    private void save(Path path) throws IOException {
        byte[] rgb = read();
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = height - 1, i = 0; y >= 0; y--) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, (rgb[i++] & 255) << 16 | (rgb[i++] & 255) << 8 | (rgb[i++] & 255));
            }
        }
        ImageIO.write(image, "png", path.toFile());
        check(path.toString());
    }

    private void video(Path path) throws IOException {
        var data = memAlloc(width * height * 3);
        byte[] rgb = new byte[data.capacity()];
        long changed = 0, spikes = 0;
        byte[] previous = null;
        try (var stream = new BufferedOutputStream(Files.newOutputStream(path))) {
            for (int i = 0; i < 180; i++) {
                render(1, i / 30f, true, true, 0, false);
                read(data).get(rgb);
                stream.write(rgb);
                if (previous != null) {
                    for (int y = 160; y < 650; y++) for (int x = 470; x < 810; x++) {
                        int k = (y * width + x) * 3;
                        int delta = Math.abs((rgb[k] & 255) - (previous[k] & 255));
                        if (delta != 0) changed++;
                        if (delta >= 12) spikes++;
                    }
                } else previous = new byte[rgb.length];
                System.arraycopy(rgb, 0, previous, 0, rgb.length);
            }
        } finally {
            memFree(data);
        }
        if (changed == 0) throw new AssertionError("Animated fields did not change within the emblem");
        System.out.printf("adjacent-frame-core-red-changed=%d, difference-at-least-12=%d%n", changed, spikes);
        check("video");
    }

    private void captures(Path output) throws IOException {
        resize(VIDEO_WIDTH, VIDEO_HEIGHT);
        render(1, 3, true, !legacy, 0, false);
        save(output.resolve(legacy ? "baseline.png" : "final.png"));
        if (legacy) {
            for (int[] size : new int[][]{{1280, 800}, {560, 900}, {2560, 1080}, {2560, 1600}}) {
                resize(size[0], size[1]);
                profile(output, "baseline-" + width + "x" + height, 1, false, 180, 0);
            }
            return;
        }
        for (int i = 1; i < VIEWS.length; i++) {
            render(1, 3, true, i == 12, i, false);
            save(output.resolve(VIEWS[i] + ".png"));
        }
        render(1, 3, true, false, 0, false);
        save(output.resolve("bloom-off.png"));
        byte[] silhouette = null;
        for (int q = 3; q >= 0; q--) {
            String name = new String[]{"ultra", "high", "medium", "low"}[q];
            render(q, 3, true, true, 0, false);
            save(output.resolve("quality-" + name + ".png"));
            render(q, 9, true, false, 1, false);
            byte[] geometry = read();
            if (silhouette != null && !Arrays.equals(silhouette, geometry)) {
                throw new AssertionError("Quality or time changed the silhouette");
            }
            silhouette = geometry;
        }
        resize(VIDEO_WIDTH * 2, VIDEO_HEIGHT * 2);
        render(-2, 3, true, true, 0, false);
        save(output.resolve("quality-reference.png"));
        resize(VIDEO_WIDTH, VIDEO_HEIGHT);
        render(3, 0, false, true, 0, false);
        byte[] still = read();
        render(3, 900, false, true, 0, false);
        if (!Arrays.equals(still, read())) throw new AssertionError("Reduced motion changed the frame");
        System.out.println("shared-silhouette=true reduced-motion-exact=true");
        for (float time : new float[]{0, 17, 3600}) {
            render(1, time, true, true, 0, false);
            save(output.resolve("time-" + (int) time + ".png"));
        }
        for (int[] size : new int[][]{{560, 900}, {2560, 1080}, {2560, 1600}, {3840, 2160}}) {
            resize(size[0], size[1]);
            render(1, 3, true, true, 0, false);
            save(output.resolve("final-" + width + "x" + height + ".png"));
        }
    }

    private int u(String uniform) { return glGetUniformLocation(screen, uniform); }

    private static void check(String where) {
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new IllegalStateException(where + ": GL error " + error);
    }

    private static byte[] asset(ZipFile jar, String name) throws IOException {
        var entry = jar.getEntry("early_genesis/" + name);
        if (entry == null) throw new IOException("Missing " + name);
        try (var input = jar.getInputStream(entry)) {
            return input.readAllBytes();
        }
    }

    private static String source(ZipFile jar, String name) throws IOException {
        return new String(asset(jar, name), StandardCharsets.UTF_8);
    }

    private static int link(String vertex, String fragment) {
        int program = glCreateProgram();
        String[] stages = {vertex, fragment};
        for (int i = 0; i < stages.length; i++) {
            int shader = glCreateShader(i == 0 ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
            glShaderSource(shader, stages[i]);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
            glDeleteShader(shader);
        }
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(program));
        return program;
    }

    @Override public void close() {
        glDeleteQueries(queries);
        glDeleteFramebuffers(new int[]{frame, glowFrame});
        glDeleteTextures(new int[]{color, field, glow});
        glDeleteVertexArrays(vao);
        glDeleteProgram(screen);
    }

    public static void main(String[] args) throws Exception {
        Path output = Files.createDirectories(Path.of(args[1]));
        String mode = args.length > 2 ? args[2] : "capture";
        Path dev = mode.equals("preview") && args.length > 3 ? Path.of(args[3]) : null;
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(32, 32, "Genesis emblem probe", 0, 0);
        try (var jar = new ZipFile(args[0])) {
            if (window == 0) throw new IllegalStateException("GLFW context creation failed");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            try (var probe = new GenesisEmblemProbe(jar, dev)) {
                switch (mode) {
                    case "preview" -> {
                        probe.resize(VIDEO_WIDTH, VIDEO_HEIGHT);
                        probe.render(1, 3, true, true, 0, false);
                        probe.save(output.resolve("preview.png"));
                        probe.render(1, 3, true, false, 0, false);
                        probe.save(output.resolve("preview-off.png"));
                    }
                    case "capture" -> probe.captures(output);
                    case "frame" -> {
                        int w = Integer.parseInt(args[3]), h = Integer.parseInt(args[4]);
                        float seconds = Float.parseFloat(args[5]);
                        int tier = Integer.parseInt(args[6]);
                        int view = Arrays.asList(VIEWS).indexOf(args[7]);
                        if (w <= 0 || h <= 0 || !Float.isFinite(seconds) || tier < 0 || tier > 3 || view < 0) {
                            throw new IllegalArgumentException("frame WIDTH HEIGHT SECONDS TIER VIEW");
                        }
                        probe.resize(w, h);
                        probe.render(tier, seconds, true, view == 0 || view == 12, view, false);
                        probe.save(output.resolve(args[7] + "-" + w + "x" + h + ".png"));
                    }
                    case "video" -> {
                        probe.resize(VIDEO_WIDTH, VIDEO_HEIGHT);
                        probe.video(output.resolve("motion.rgb"));
                    }
                    case "profile" -> {
                        for (int[] size : new int[][]{{1280, 800}, {560, 900}, {2560, 1080}, {2560, 1600}, {3840, 2160}}) {
                            probe.resize(size[0], size[1]);
                            probe.profile(output, "high-" + probe.width + "x" + probe.height, 1, true, 240, 0);
                            probe.profile(output, "off-" + probe.width + "x" + probe.height, 1, false, 240, 0);
                        }
                        probe.resize(VIDEO_WIDTH, VIDEO_HEIGHT);
                        for (int q : new int[]{3, 2, 0}) {
                            probe.profile(output, "tier-" + q, q, true, 240, 0);
                        }
                        probe.resize(VIDEO_WIDTH * 2, VIDEO_HEIGHT * 2);
                        probe.profile(output, "tier-reference", -2, true, 240, 0);
                    }
                    case "stress" -> {
                        probe.resize(2560, 1600);
                        probe.profile(output, "stress", 1, true, 240, 120);
                    }
                    default -> throw new IllegalArgumentException(mode);
                }
            }
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
