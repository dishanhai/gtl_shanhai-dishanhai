package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

class HelioliftLeaderTest {
    private static final int SIDE = 128;
    private int program;

    private static String shader(String extension) throws IOException {
        String path = "/assets/gt_shanhai/shaders/core/heliolift_leader." + extension;
        try (var in = HelioliftLeaderTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void programUsesGuiVerticesAndFallsBackBeforeRegistration() throws IOException {
        var json = JsonParser.parseString(shader("json")).getAsJsonObject();
        assertEquals("gt_shanhai:heliolift_leader", json.get("vertex").getAsString());
        assertEquals("gt_shanhai:heliolift_leader", json.get("fragment").getAsString());
        assertEquals(JsonParser.parseString("[\"Position\",\"Color\",\"UV0\"]"), json.get("attributes"));
        var counts = Map.of("ModelViewMat", 16, "ProjMat", 16, "Route", 4, "Marker", 2);
        var uniforms = json.getAsJsonArray("uniforms");
        assertEquals(counts.size(), uniforms.size());
        for (var u : uniforms) {
            var uniform = u.getAsJsonObject();
            int count = counts.get(uniform.get("name").getAsString());
            assertEquals(count, uniform.get("count").getAsInt());
            assertEquals(count, uniform.getAsJsonArray("values").size());
            assertEquals(count == 16 ? "matrix4x4" : "float", uniform.get("type").getAsString());
        }
        assertFalse(HelioliftLeader.draw(null, 0, 0, 0, 0, 0, 4, -1, true, true));
    }

    @Test
    @EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
    void frontBackAndDegenerateRoutes() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(SIDE, SIDE, "Heliolift leader check", 0, 0);
        try {
            assertNotEquals(0L, window);
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            prepare();
            var front = draw(24, 30, 64, 48, 84, 12, false, true);
            front.ink(24, 30);
            front.ink(28, 34);
            front.dark(28, 30);
            front.ink(36, 30);
            front.ink(56, 54);
            front.ink(88, 78);
            front.ink(98, 78);
            front.ink(108, 78);
            front.clear(112, 78);
            front.clear(24, 64);
            front.clear(80, 30);
            var ok = draw(24, 30, 64, 48, 84, 12, false, false);
            ok.ink(28, 30);
            ok.dark(28, 34);
            var back = draw(24, 30, 64, 48, 84, 12, true, true);
            // Distances 35 and 40 along the diagonal, then 82 and 86 after the turn.
            back.dark(52, 51);
            back.ink(56, 54);
            back.dark(90, 78);
            back.ink(94, 78);
            assertTrue(front.red(16, 38) > .6f);
            back.dark(16, 38);
            back.ink(36, 30);
            draw(60, 60, 0, 33, -16, 5, false, true).ink(60, 80);
            draw(120, 93, -52, 0, -68, 5, false, true).ink(75, 93);
            draw(5, 65, 0, 0, 97, 5, false, true).ink(74, 65);
            draw(115, 120, -70, -60, -70, 5, false, false).ink(80, 90);
            draw(64, 112, 40, -70, -22, 5, false, false).ink(50, 42);
            for (boolean behind : new boolean[]{true, false}) {
                var pin = draw(64, 64, 0, 0, 0, 4, behind, true);
                pin.ink(64, 64);
                pin.clear(71, 64);
                draw(0, 0, 82, 19, 110, 4, behind, false).ink(0, 0);
                draw(127, 127, -55, -33, -66, 4, behind, true).ink(127, 127);
            }
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private void prepare() throws IOException {
        program = glCreateProgram();
        attach(GL_VERTEX_SHADER, "vsh");
        attach(GL_FRAGMENT_SHADER, "fsh");
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "Color");
        glBindAttribLocation(program, 2, "UV0");
        glLinkProgram(program);
        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), () -> glGetProgramInfoLog(program));
        glUseProgram(program);
        glUniformMatrix4fv(location("ModelViewMat"), false, new Matrix4f().get(new float[16]));
        var ortho = new Matrix4f().setOrtho2D(0, SIDE, 0, SIDE);
        glUniformMatrix4fv(location("ProjMat"), false, ortho.get(new float[16]));
        glBindVertexArray(glGenVertexArrays());
        glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, 0L);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, 24, 12L);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 24, 16L);
        // Keep floating-point output so an invalid projection cannot silently become a black byte.
        glBindFramebuffer(GL_FRAMEBUFFER, glGenFramebuffers());
        glBindRenderbuffer(GL_RENDERBUFFER, glGenRenderbuffers());
        glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA32F, SIDE, SIDE);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER,
                glGetInteger(GL_RENDERBUFFER_BINDING));
        assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
        glViewport(0, 0, SIDE, SIDE);
    }

    private void attach(int stage, String extension) throws IOException {
        int id = glCreateShader(stage);
        glShaderSource(id, shader(extension));
        glCompileShader(id);
        assertEquals(GL_TRUE, glGetShaderi(id, GL_COMPILE_STATUS), () -> glGetShaderInfoLog(id));
        glAttachShader(program, id);
        glDeleteShader(id);
    }

    private int location(String name) {
        int location = glGetUniformLocation(program, name);
        assertTrue(location >= 0, name);
        return location;
    }

    private Image draw(int x, int y, int bend, int rise, int end, int radius, boolean back, boolean fault) {
        var builder = new BufferBuilder(128);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        var pose = new Matrix4f().translation(.5f, .5f, 0);
        HelioliftLeader.emit(builder, pose, x, y, bend, rise, end, radius, 0xffff9481);
        var data = builder.end();
        try {
            assertEquals(4, data.drawState().vertexCount());
            glBufferData(GL_ARRAY_BUFFER, data.vertexBuffer(), GL_STREAM_DRAW);
        } finally {
            data.release();
        }
        glUniform4f(location("Route"), bend, rise, end, radius);
        glUniform2f(location("Marker"), back ? 1 : 0, fault ? 1 : 0);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        float[] pixels = new float[SIDE * SIDE * 4];
        glReadPixels(0, 0, SIDE, SIDE, GL_RGBA, GL_FLOAT, pixels);
        for (int i = 0; i < pixels.length; i++) {
            float v = pixels[i];
            if (!Float.isFinite(v) || v < 0 || v > 1) {
                fail("Pixel " + i / 4 % SIDE + "," + i / 4 / SIDE + " channel " + i % 4 + " = " + v);
            }
        }
        return new Image(pixels);
    }

    private record Image(float[] pixels) {
        float red(int x, int y) { return pixels[4 * (y * SIDE + x)]; }
        float alpha(int x, int y) { return pixels[4 * (y * SIDE + x) + 3]; }
        void ink(int x, int y) { assertTrue(red(x, y) * alpha(x, y) > .86f, x + "," + y); }
        void dark(int x, int y) { assertTrue(red(x, y) < .20f && alpha(x, y) > .8f, x + "," + y); }
        void clear(int x, int y) { assertEquals(0f, alpha(x, y), x + "," + y); }
    }
}
