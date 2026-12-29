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
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status.*;
import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftTraceStrip.completed;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

class HelioliftTraceStripTest {
    private static final int WIDTH = 300, HEIGHT = 11, COUNT = 18;

    @Test
    void onlyCreditChecksBeforeALocatedStop() {
        for (int count = 1; count <= 32; count++) {
            assertEquals(count + 2, completed(count, new BeamTrace(count, null, null), CLEAR));
            for (int end = 0; end <= 1; end++) {
                var trace = new BeamTrace(0, null, end);
                assertEquals(end, completed(count, trace, LENS));
                assertEquals(end, completed(count, trace, UNLOADED));
                assertEquals(-1, completed(count, trace, BLOCKED));
            }
            for (int i = 0; i < count; i++) {
                var trace = new BeamTrace(i, i, null);
                assertEquals(i + 2, completed(count, trace, BLOCKED));
                assertEquals(i + 2, completed(count, trace, UNLOADED));
                assertEquals(-1, completed(count, trace, LENS));
            }
            for (var status : values()) {
                assertEquals(-1, completed(count, new BeamTrace(0, null, null), status));
                assertEquals(-1, completed(count, new BeamTrace(count, count, null), status));
                assertEquals(-1, completed(count, new BeamTrace(0, 0, 0), status));
            }
        }
    }

    private static String resource(String suffix) throws IOException {
        String path = "/assets/gt_shanhai/shaders/core/heliolift_trace." + suffix;
        try (var stream = HelioliftTraceStripTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void guiQuadContractAndFallbackBeforeRegistration() throws IOException {
        var json = JsonParser.parseString(resource("json")).getAsJsonObject();
        assertEquals("gt_shanhai:heliolift_trace", json.get("vertex").getAsString());
        assertEquals("gt_shanhai:heliolift_trace", json.get("fragment").getAsString());
        assertEquals(JsonParser.parseString("[\"Position\",\"Color\",\"UV0\"]"), json.get("attributes"));
        assertEquals(0, json.getAsJsonArray("samplers").size());
        var uniforms = json.getAsJsonArray("uniforms");
        assertEquals(2, uniforms.size());
        for (int i = 0; i < 2; i++) {
            var uniform = uniforms.get(i).getAsJsonObject();
            assertEquals(i == 0 ? "ModelViewMat" : "ProjMat", uniform.get("name").getAsString());
            assertEquals("matrix4x4", uniform.get("type").getAsString());
            assertEquals(16, uniform.get("count").getAsInt());
            assertEquals(16, uniform.getAsJsonArray("values").size());
        }
        assertFalse(HelioliftTraceStrip.draw(null, 0, 0, WIDTH, HEIGHT, COUNT,
                new BeamTrace(0, null, null), UNLOADED, false));
    }

    @Test
    @EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
    void markerHeightLensOrderHatchingAndPendingColour() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(WIDTH, HEIGHT, "Heliolift trace check", 0, 0);
        try {
            assertNotEquals(0L, window);
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            prepare();
            var normal = new HelioliftPalette(false);
            var high = new HelioliftPalette(true);
            int verified = normal.getClear() & 0xffffff;
            int warning = normal.getWarning() & 0xffffff;
            var blocked = draw(new BeamTrace(8, 8, null), BLOCKED, false);
            assertEquals(verified, blocked.rgb(1, 0));
            assertEquals(verified, blocked.rgb(WIDTH - 2, 0));
            assertEquals(verified, blocked.rgb(126, 5));
            assertEquals(0, blocked.rgb(126, 0));
            assertEquals(warning, blocked.rgb(142, 0));
            assertEquals(warning, blocked.rgb(142, 5));
            blocked.hatched(159);
            var source = draw(new BeamTrace(0, null, 0), LENS, false);
            assertEquals(warning, source.rgb(1, 5));
            source.hatched(WIDTH - 2);
            source.hatched(14);
            var sink = draw(new BeamTrace(0, null, 1), UNLOADED, false);
            assertEquals(verified, sink.rgb(1, 5));
            assertEquals(normal.getPending() & 0xffffff, sink.rgb(WIDTH - 2, 5));
            sink.hatched(14);
            var unknown = draw(new BeamTrace(0, null, null), UNLOADED, false);
            unknown.hatched(1);
            unknown.hatched(14);
            unknown.hatched(WIDTH - 2);
            var pending = draw(new BeamTrace(0, 0, null), UNLOADED, true);
            assertEquals(high.getPending() & 0xffffff, pending.rgb(14, 0));
            assertEquals(high.getClear() & 0xffffff, pending.rgb(WIDTH - 2, 5));
            var fault = draw(new BeamTrace(8, 8, null), BLOCKED, true);
            assertEquals(high.getWarning() & 0xffffff, fault.rgb(142, 5));
            var clear = draw(new BeamTrace(COUNT, null, null), CLEAR, false);
            for (int x = 0; x < WIDTH; x++) {
                assertTrue(clear.rgb(x, 5) == 0 || clear.rgb(x, 5) == verified);
            }
            assertEquals(verified, clear.rgb(286, 5));
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private void prepare() throws IOException {
        int program = glCreateProgram();
        for (int stage : new int[]{GL_VERTEX_SHADER, GL_FRAGMENT_SHADER}) {
            int shader = glCreateShader(stage);
            glShaderSource(shader, resource(stage == GL_VERTEX_SHADER ? "vsh" : "fsh"));
            glCompileShader(shader);
            assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), () -> glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
            glDeleteShader(shader);
        }
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "Color");
        glBindAttribLocation(program, 2, "UV0");
        glLinkProgram(program);
        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), () -> glGetProgramInfoLog(program));
        glUseProgram(program);
        var ortho = new Matrix4f().setOrtho2D(0, WIDTH, 0, HEIGHT);
        glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false, ortho.get(new float[16]));
        glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false, new Matrix4f().get(new float[16]));
        glBindVertexArray(glGenVertexArrays());
        glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, 0L);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, 24, 12L);
        glVertexAttribPointer(2, 2, GL_FLOAT, false, 24, 16L);
        glDisable(GL_DITHER);
        glViewport(0, 0, WIDTH, HEIGHT);
    }

    private Image draw(BeamTrace trace, HelioliftSurvey.Status status, boolean contrast) {
        var builder = new BufferBuilder(128);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        HelioliftTraceStrip.emit(builder, new Matrix4f(), 0, 0, WIDTH, HEIGHT, COUNT, trace, status, contrast);
        var data = builder.end();
        try {
            assertEquals(4, data.drawState().vertexCount());
            glBufferData(GL_ARRAY_BUFFER, data.vertexBuffer(), GL_STREAM_DRAW);
        } finally {
            data.release();
        }
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        var pixels = ByteBuffer.allocateDirect(WIDTH * HEIGHT * 4);
        glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        return new Image(pixels);
    }

    private record Image(ByteBuffer pixels) {
        int rgb(int x, int y) {
            return pixels.getInt(4 * (y * WIDTH + x)) >>> 8;
        }

        void hatched(int x) {
            boolean dark = false, light = false;
            for (int y = 0; y < HEIGHT; y++) {
                int color = rgb(x, y);
                dark |= color == 0x273147;
                light |= color == 0x657594;
                assertTrue(color == 0 || color == 0x273147 || color == 0x657594);
            }
            assertTrue(dark && light, "Expected both hatch shades at " + x);
        }
    }
}
