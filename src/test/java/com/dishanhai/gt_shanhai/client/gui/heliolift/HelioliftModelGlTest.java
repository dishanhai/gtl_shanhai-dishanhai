package com.dishanhai.gt_shanhai.client.gui.heliolift;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

/** Draw the terminal's actual shader pair on packed face and ribbon quads in a hidden context. */
@EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
class HelioliftModelGlTest {
    private static final int SIDE = 96;
    private static final int RIBBON = 18;
    private static final float IDLE = -128;
    private static long window;
    private static int program, vao, buffer;

    @BeforeAll
    static void init() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        window = glfwCreateWindow(SIDE, SIDE, "Heliolift model check", 0, 0);
        assertNotEquals(0L, window);
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        System.out.println(glGetString(GL_RENDERER) + " " + glGetString(GL_VERSION));
        program = glCreateProgram();
        attach(GL_VERTEX_SHADER, "vsh");
        attach(GL_FRAGMENT_SHADER, "fsh");
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "Color");
        glBindAttribLocation(program, 2, "UV0");
        glLinkProgram(program);
        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), () -> glGetProgramInfoLog(program));
        glUseProgram(program);
        vao = glGenVertexArrays();
        glBindVertexArray(vao);
        buffer = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, buffer);
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, 0L);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, 24, 12L);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 24, 16L);
        float[] identity = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        glUniformMatrix4fv(location("ModelViewMat"), false, identity);
        glUniformMatrix4fv(location("Orbit"), false, identity);
        glUniform3f(location("Tint"), .86f, .76f, .96f);
        glUniform1f(location("Radius"), 92.5f);
        glViewport(0, 0, SIDE, SIDE);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_DITHER);
    }

    private static void attach(int stage, String extension) throws IOException {
        var path = "/assets/gt_shanhai/shaders/core/heliolift_model." + extension;
        try (var in = HelioliftModelGlTest.class.getResourceAsStream(path)) {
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

    private static int location(String name) {
        int id = glGetUniformLocation(program, name);
        assertTrue(id >= 0, name);
        return id;
    }

    @AfterAll
    static void release() {
        if (window != 0) {
            glDeleteBuffers(buffer);
            glDeleteVertexArrays(vao);
            glUseProgram(0);
            glDeleteProgram(program);
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            glfwDestroyWindow(window);
        }
        glfwTerminate();
    }

    private static void geometry(int part, int face, int y) {
        boolean ribbon = part == RIBBON;
        var bytes = ByteBuffer.allocateDirect(4 * 24).order(ByteOrder.nativeOrder());
        for (int i = 0; i < 4; i++) {
            float u = (i & 1) - .5f, v = (i >> 1) - .5f;
            if (ribbon) bytes.putFloat(62.5f + 19 * u).putFloat(0).putFloat(0);
            else bytes.putFloat(u).putFloat(y + v).putFloat(52.5f);
            bytes.put((byte) part).put((byte) face).put((byte) 0).put((byte) 255);
            bytes.putFloat(ribbon ? u + .5f : u).putFloat(ribbon ? 2 * v : v);
        }
        glBufferData(GL_ARRAY_BUFFER, bytes.flip(), GL_STATIC_DRAW);
        float sx = ribbon ? .08f : 1.6f, sy = ribbon ? .2f : 1.6f;
        float[] projection = {sx,0,0,0, 0,sy,0,0, 0,0,-.01f,0, ribbon ? -62.5f*sx : 0,-y*sy,0,1};
        glUniformMatrix4fv(location("ProjMat"), false, projection);
    }

    private static int sample(float phase, int mask, int path, int part, float layer, boolean contrast) {
        glUniform4f(location("Reading"), phase, mask, path, part);
        glUniform1f(location("SurveyLayer"), layer);
        glUniform1f(location("Contrast"), contrast ? 1 : 0);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        int[] pixel = new int[1];
        // Sample just outside the white centreline of the ribbon.
        glReadPixels(SIDE / 2, SIDE / 2 + 4, 1, 1, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, pixel);
        assertEquals(GL_NO_ERROR, glGetError());
        return pixel[0] & 0xffffff;
    }

    private static int red(int pixel) { return pixel & 255; }
    private static int green(int pixel) { return pixel >> 8 & 255; }
    private static int blue(int pixel) { return pixel >> 16 & 255; }

    @Test
    void onlyTheMatchingBitEnablesARibbonEvenWhileFocusedOrScanning() {
        for (int i = 0; i < 8; i++) {
            geometry(RIBBON, i, 0);
            int bit = 1 << i;
            assertEquals(0, sample(.4f, 255 ^ bit, i, -1, 0, false));
            int plain = sample(0, bit, -1, -1, IDLE, false);
            int selected = sample(0, bit, i, -1, IDLE, false);
            assertTrue(red(plain) > green(plain) + 60);
            assertTrue(green(selected) > green(plain) + 40);
            assertEquals(plain, sample(0, bit, (i + 1) % 8, -1, 0, false));
        }
    }

    @Test
    void taperedRibbonRemainsCentredAndStableDuringSubpixelMotion() {
        geometry(RIBBON, 0, 0);
        // Project the tapered quad to approximately four pixels at its midpoint.
        float sx = .08f, sy = 8f / (SIDE * 6.3f);
        int min = Integer.MAX_VALUE, max = 0;
        int[] column = new int[SIDE];
        for (int i = -16; i <= 16; i++) {
            float offset = i / 33f;
            float[] projection = {sx,0,0,0, 0,sy,0,0, 0,0,-.01f,0, -62.5f*sx,(1-2*offset)/SIDE,0,1};
            glUniformMatrix4fv(location("ProjMat"), false, projection);
            sample(0, 1, -1, -1, IDLE, false);
            glReadPixels(SIDE / 2, 0, 1, SIDE, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, column);
            int energy = 0, moment = 0;
            for (int row = 0; row < SIDE; row++) {
                energy += green(column[row]);
                moment += row * green(column[row]);
            }
            assertTrue(energy > 0);
            if (i == 0) assertEquals(SIDE / 2., (double) moment / energy, .2, "centre at the quad diagonal");
            min = Math.min(min, energy);
            max = Math.max(max, energy);
        }
        assertTrue(max - min < .15 * max, "ribbon flicker: " + min + ".." + max);
    }

    @Test
    void amberLocatorReservesGoldForTheSelectedBlockAndLightsOppositeBevelsDifferently() {
        geometry(14, 4, 0);
        int context = sample(0, 255, -1, 7, IDLE, false);
        assertTrue(red(context) > 2 * green(context) && blue(context) >= green(context));
        int selected = sample(0, 255, -1, 14, IDLE, false);
        assertTrue(green(selected) > green(context) + 60);
        geometry(1, 4, 0);
        sample(0, 255, -1, 7, IDLE, false);
        int[] strip = new int[SIDE];
        glReadPixels(0, SIDE / 2, SIDE, 1, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, strip);
        // The projected plate is 0.8 * SIDE wide. Light arrives from upper left.
        int offset = Math.round(.34f * SIDE);
        assertTrue(green(strip[SIDE / 2 - 1 - offset]) > green(strip[SIDE / 2 + offset]) + 10);
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test
    void focusUsesGoldAndChangingPhaseCannotChangeTheSelectedMaterial() {
        for (int id = 0; id < RIBBON; id++) {
            geometry(id, 4, 0);
            int gold = sample(0, 255, -1, id, IDLE, false);
            assertTrue(red(gold) > green(gold) && green(gold) > blue(gold) + 50);
            assertEquals(gold, sample(1.3f, 0, -1, id, IDLE, false));
            int dim = sample(0, 255, -1, (id + 1) % RIBBON, IDLE, false);
            assertTrue(green(gold) > green(dim));
        }
    }

    @Test
    void sweepFollowsSignedLocalHeightAndIdleRestoresTheUnmodifiedPanel() {
        for (int y : new int[]{-88, -60, 0, 74, 88}) {
            geometry(1, 4, y);
            int idle = sample(0, 255, -1, -1, IDLE, false);
            int lit = sample(0, 255, -1, -1, y, false);
            assertTrue(red(lit) > red(idle) + 80 && green(lit) > green(idle) + 50);
            assertEquals(idle, sample(0, 255, -1, -1, IDLE, false));
            assertTrue(red(sample(0, 255, -1, -1, IDLE, true)) < red(idle));
        }
    }

    @Test
    void neutralMetalEmissiveRedAndVioletLatticeRemainDistinctAtRest() {
        geometry(1, 4, 0);
        int alloy = sample(0, 255, -1, -1, IDLE, false);
        assertTrue(Math.abs(red(alloy) - blue(alloy)) < 15);
        geometry(6, 4, 0);
        int hot = sample(0, 255, -1, -1, IDLE, false);
        assertTrue(red(hot) > 2 * green(hot));
        assertNotEquals(hot, sample(.4f, 255, -1, -1, IDLE, false));
        // At phase zero the equatorial highlight is white. Sample its violet falloff too.
        geometry(12, 4, 0);
        int peak = sample(0, 255, -1, -1, IDLE, false);
        assertTrue(Math.min(red(peak), Math.min(green(peak), blue(peak))) >= 245);
        geometry(12, 4, 30);
        int grid = sample(0, 255, -1, -1, IDLE, false);
        assertTrue(blue(grid) > red(grid) && red(grid) > green(grid) + 20 && blue(grid) > blue(alloy) + 80);
    }
}
