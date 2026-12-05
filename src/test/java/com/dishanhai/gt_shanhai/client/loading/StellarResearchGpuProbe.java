package com.dishanhai.gt_shanhai.client.loading;

import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Exercises the workspace's shipped sky shader in a standalone OpenGL context. */
/** Comparison probe for the retained legacy stellar_research_sky program. */
public final class StellarResearchGpuProbe {
    private static final Path SHADERS = Path.of("src/main/resources/assets/gt_shanhai/shaders/core");
    private static final Path REPORT = Path.of("build/reports/stellar-research-v3");
    private static final int FRAMES = 1200;

    public static void main(String[] args) throws Exception {
        System.out.println("Legacy stellar_research_sky benchmark");
        if (!glfwInit()) throw new IllegalStateException("GLFW init failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(32, 32, "Stellar Research GPU probe", 0, 0);
        try {
            if (window == 0) throw new IllegalStateException("No OpenGL 3.3 context");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            Files.createDirectories(REPORT);
            var report = new StringBuilder(glGetString(GL_RENDERER)).append(" / ").append(glGetString(GL_VERSION)).append('\n');
            report.append("case,frames,gpuP50_ms,gpuP95_ms,gpuP99_ms,gpuP999_ms,gpuMax_ms\n");
            int vertex = shader(GL_VERTEX_SHADER, "vsh");
            int fragment = shader(GL_FRAGMENT_SHADER, "fsh");
            int program = link(vertex, fragment);
            glDeleteShader(fragment);
            glUseProgram(program);
            int vao = glGenVertexArrays();
            int vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, new float[]{0, 0, 0, 1, 1, 0, 1, 1}, GL_STATIC_DRAW);
            int uv = glGetAttribLocation(program, "UV0");
            glEnableVertexAttribArray(uv);
            glVertexAttribPointer(uv, 2, GL_FLOAT, false, 0, 0L);
            try {
                for (int quality = 0; quality <= 4; quality++) {
                    verify(program, 1280, 720, quality * .25f, "720p-q" + quality, report);
                }
                verify(program, 1920, 1080, 1, "1080p-q4", report);
                verify(program, 900, 1440, 1, "portrait-q4", report);
                var original = System.getProperty("stellarResearch.baseline", "");
                if (!original.isBlank()) {
                    int baselineFragment = compile(GL_FRAGMENT_SHADER, Files.readString(Path.of(original)));
                    int baseline = link(vertex, baselineFragment);
                    try {
                        glUseProgram(baseline);
                        verify(baseline, 1280, 720, 1, "baseline-720p-q4", report);
                        verify(baseline, 1920, 1080, 1, "baseline-1080p-q4", report);
                    } finally {
                        glDeleteProgram(baseline);
                        glDeleteShader(baselineFragment);
                    }
                }
            } finally {
                glDeleteBuffers(vbo);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
                glDeleteShader(vertex);
            }
            Files.writeString(REPORT.resolve("sky-gpu.csv"), report);
            System.out.print(report);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void verify(int program, int width, int height, float quality, String name, StringBuilder report) throws Exception {
        int framebuffer = glGenFramebuffers();
        int texture = glGenTextures();
        int[] timers = new int[FRAMES];
        glGenQueries(timers);
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Incomplete probe target");
            glViewport(0, 0, width, height);
            glUniform1f(uniform(program, "SkyAspect"), (float) width / height);
            glUniform1f(uniform(program, "ResearchBand"), 3.5f);
            glUniform1f(uniform(program, "ResearchQuality"), quality);
            glUniform1f(uniform(program, "ResearchFold"), .0f);
            int startupWave = glGetUniformLocation(program, "StartupWave");
            if (startupWave >= 0) glUniform1f(startupWave, .48f);
            glUniform1i(uniform(program, "ResearchEffects"), 31);
            int stellarState = glGetUniformLocation(program, "StellarState");
            if (stellarState >= 0) glUniform3f(stellarState, 3, .72f, 1);
            int time = uniform(program, "SkyTime");
            int parallax = uniform(program, "SkyParallax");
            for (int frame = -16; frame < FRAMES; frame++) {
                float phase = frame * .026f;
                glUniform1f(time, phase);
                glUniform2f(parallax, (float) Math.sin(phase) * .8f, (float) Math.cos(phase) * .6f);
                if (frame >= 0) glBeginQuery(GL_TIME_ELAPSED, timers[frame]);
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                if (frame >= 0) glEndQuery(GL_TIME_ELAPSED);
            }
            double[] times = new double[FRAMES];
            for (int i = 0; i < FRAMES; i++) times[i] = glGetQueryObjectui64(timers[i], GL_QUERY_RESULT) / 1_000_000.0;
            Arrays.sort(times);
            report.append(String.format(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f%n", name, FRAMES,
                    percentile(times, .5), percentile(times, .95), percentile(times, .99), percentile(times, .999), times[FRAMES - 1]));

            glUniform2f(parallax, 0, 0);
            glUniform1f(time, 0);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
            var first = read(width, height);
            if (stellarState >= 0) {
                glUniform1f(time, (float) (2 * Math.PI));
                glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                var last = read(width, height);
                long difference = 0;
                for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                    int a = first.getRGB(x, y), b = last.getRGB(x, y);
                    for (int shift = 0; shift < 24; shift += 8) difference += Math.abs((a >>> shift & 255) - (b >>> shift & 255));
                }
                if (difference > (long) width * height / 20) throw new AssertionError("Animation has a discontinuous phase seam: " + name);
            }
            if (first.getRGB((int) (width * .63), height / 2) == first.getRGB(1, 1)) throw new AssertionError("Uniform sky");
            if (glGetError() != GL_NO_ERROR) throw new AssertionError("GL error: " + name);
            ImageIO.write(first, "png", REPORT.resolve(name + ".png").toFile());
        } finally {
            glDeleteQueries(timers);
            glDeleteTextures(texture);
            glDeleteFramebuffers(framebuffer);
        }
    }

    static BufferedImage read(int width, int height) {
        var pixels = MemoryUtil.memAlloc(width * height * 4);
        try {
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int position = (y * width + x) * 4;
                image.setRGB(x, height - y - 1, (pixels.get(position) & 255) << 16 |
                        (pixels.get(position + 1) & 255) << 8 | (pixels.get(position + 2) & 255));
            }
            return image;
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    private static int shader(int type, String extension) throws Exception {
        String source = Files.readString(SHADERS.resolve("stellar_research_sky." + extension));
        if (type == GL_FRAGMENT_SHADER) {
            source = source.replace("#moj_import <gt_shanhai:stellar_photosphere.glsl>",
                    Files.readString(SHADERS.resolve("../include/stellar_photosphere.glsl")));
        }
        return compile(type, source);
    }

    static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) throw new AssertionError(glGetShaderInfoLog(shader));
        return shader;
    }

    static int link(int vertex, int fragment) {
        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) throw new AssertionError(glGetProgramInfoLog(program));
        return program;
    }

    static int uniform(int program, String name) {
        int location = glGetUniformLocation(program, name);
        if (location < 0) throw new AssertionError("Missing shader uniform " + name);
        return location;
    }

    static double percentile(double[] sorted, double quantile) {
        return sorted[(int) Math.ceil(sorted.length * quantile) - 1];
    }
}
