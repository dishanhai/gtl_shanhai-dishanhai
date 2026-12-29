package com.dishanhai.gt_shanhai.client.gui.heliolift;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

/** Exercise the shared vertex stage and both terminal skies on a render-capable test host. */
@EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
class HelioliftSkyGlTest {
    private static final int WIDTH = 240, HEIGHT = 135;
    private static final int STYLES = SkyStyle.values().length - 1;
    private static long window;
    private static int sky, chart, vao, buffer;

    @BeforeAll
    static void open() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        window = glfwCreateWindow(WIDTH, HEIGHT, "Heliolift sky check", 0, 0);
        assertNotEquals(0L, window);
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        glDisable(GL_DITHER);
        glViewport(0, 0, WIDTH, HEIGHT);
        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        buffer = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        // The model lies left of centre and below the midpoint. The top of the GUI has negative V.
        glBufferData(GL_ARRAY_BUFFER, new float[]{
                -1,-1,0, -2,1.4f,  1,-1,0, 3,1.4f,
                -1, 1,0, -2,-1.4125f, 1,1,0, 3,-1.4125f
        }, GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, 12L);
        sky = program("sky");
        glUniform4f(location(sky, "View"), 2, 1.4125f, 3, 1.4f);
        chart = program("chart");
        glUniform4f(location(chart, "ColorModulator"), 1, 1, 1, 1);
        glUniform3f(location(chart, "Tint"), .76f, .70f, 1);
    }

    private static int program(String fragment) throws IOException {
        int program = glCreateProgram();
        attach(program, GL_VERTEX_SHADER, "chart.vsh");
        attach(program, GL_FRAGMENT_SHADER, fragment + ".fsh");
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "UV0");
        glLinkProgram(program);
        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), () -> glGetProgramInfoLog(program));
        glUseProgram(program);
        float[] identity = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        glUniformMatrix4fv(location(program, "ModelViewMat"), false, identity);
        glUniformMatrix4fv(location(program, "ProjMat"), false, identity);
        return program;
    }

    private static void attach(int program, int stage, String file) throws IOException {
        var path = "/assets/gt_shanhai/shaders/core/heliolift_" + file;
        try (var in = HelioliftSkyGlTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            int shader = glCreateShader(stage);
            try {
                glShaderSource(shader, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                glCompileShader(shader);
                assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), () -> glGetShaderInfoLog(shader));
                glAttachShader(program, shader);
            } finally {
                glDeleteShader(shader);
            }
        }
    }

    private static int location(int program, String name) {
        int location = glGetUniformLocation(program, name);
        assertTrue(location >= 0, name);
        return location;
    }

    private static int[] draw(int program, float phase, int style, int spectrum, boolean contrast) {
        glUseProgram(program);
        glUniform4f(location(program, "Scene"), phase, style, contrast ? 1 : 0, spectrum);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        int[] pixels = new int[WIDTH * HEIGHT];
        glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        assertEquals(GL_NO_ERROR, glGetError());
        return pixels;
    }

    private static void select(int style, int spectrum) {
        glUseProgram(sky);
        // The limb takes the weight left over after both banks.
        float[] weights = new float[STYLES];
        weights[style] = 1;
        glUniform4f(location(sky, "Weights"), weights[0], weights[1], weights[2], weights[3]);
        glUniform4f(location(sky, "Tones"), spectrum, spectrum, spectrum, spectrum);
        glUniform1f(location(sky, "LimbTone"), spectrum);
        glUniform4f(location(sky, "LiftWeights"), weights[5], weights[6], weights[7], weights[8]);
        glUniform4f(location(sky, "LiftTones"), spectrum, spectrum, spectrum, spectrum);
    }

    @Test
    void eachStyleMovesReturnsToItsStillFrameAndDimsForContrast() {
        int[][] still = new int[STYLES][];
        for (int i = 0; i < still.length; i++) {
            select(i, 6);
            still[i] = draw(sky, 0, i, 6, false);
            for (int j = 0; j < i; j++) assertFalse(Arrays.equals(still[i], still[j]), i + " vs " + j);
            assertFalse(Arrays.equals(still[i], draw(sky, 1.5f, i, 6, false)));
            assertArrayEquals(still[i], draw(sky, 0, i, 6, false));
            int[] dim = draw(sky, 0, i, 6, true);
            for (int j = 0; j < dim.length; j++) {
                for (int shift = 0; shift <= 16; shift += 8) {
                    int plain = (still[i][j] >>> shift) & 255;
                    int reduced = (dim[j] >>> shift) & 255;
                    assertEquals(plain * .24, reduced, 1.0);
                }
            }
        }
    }

    @Test
    void changingTheDestinationPreservesEveryVisibleLayerAndItsSpectrum() {
        glUseProgram(sky);
        glUniform4f(location(sky, "Weights"), .125f, .0625f, .125f, .125f);
        glUniform4f(location(sky, "Tones"), 2, 5, 6, 1);
        glUniform1f(location(sky, "LimbTone"), 4);
        glUniform4f(location(sky, "LiftWeights"), .125f, .125f, .0625f, .125f);
        glUniform4f(location(sky, "LiftTones"), 4, 0, 3, 6);
        int[] interrupted = draw(sky, .9f, 0, 2, false);
        for (int i = 1; i < STYLES; i++) assertArrayEquals(interrupted, draw(sky, .9f, i, 6, false));
        int[][] spectra = new int[7][];
        for (int i = 0; i < spectra.length; i++) {
            select(3, i);
            spectra[i] = draw(sky, .9f, 3, i, false);
            for (int j = 0; j < i; j++) assertFalse(Arrays.equals(spectra[i], spectra[j]), i + " vs " + j);
        }
    }

    @Test
    void losingTheSkyKeepsAnIndigoBackdropIndependentOfTheBadgeTint() {
        glUseProgram(chart);
        glUniform3f(location(chart, "Tint"), .76f, .70f, 1);
        int[] first = draw(chart, 0, 0, 96, false);
        int[] badge = draw(chart, 0, 1, 96, false);
        glUniform3f(location(chart, "Tint"), 1, .7f, .35f);
        assertArrayEquals(first, draw(chart, 0, 0, 96, false));
        assertFalse(Arrays.equals(badge, draw(chart, 0, 1, 96, false)));
        long indigo = Arrays.stream(first).filter(p -> (p >>> 16 & 255) > (p & 255)).count();
        assertTrue(indigo > first.length * .9);
    }

    @AfterAll
    static void close() {
        if (window != 0) {
            glDeleteBuffers(buffer);
            glDeleteVertexArrays(vao);
            glUseProgram(0);
            glDeleteProgram(chart);
            glDeleteProgram(sky);
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            glfwDestroyWindow(window);
        }
        glfwTerminate();
    }
}
