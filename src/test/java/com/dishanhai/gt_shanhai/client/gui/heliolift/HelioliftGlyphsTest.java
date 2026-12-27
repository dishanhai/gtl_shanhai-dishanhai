package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

class HelioliftGlyphsTest {
    private static String resource(String path) throws IOException {
        try (var in = HelioliftGlyphsTest.class.getResourceAsStream("/assets/gt_shanhai/" + path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void shaderBindsOneLineTableAndTwoMatrices() throws IOException {
        var json = JsonParser.parseString(resource("shaders/core/heliolift_glyph.json")).getAsJsonObject();
        assertEquals("gt_shanhai:heliolift_glyph", json.get("vertex").getAsString());
        assertEquals("gt_shanhai:heliolift_glyph", json.get("fragment").getAsString());
        assertEquals(JsonParser.parseString("[\"Position\",\"Color\",\"UV0\"]"), json.get("attributes"));
        assertEquals(JsonParser.parseString("[{\"name\":\"Sampler0\"}]"), json.get("samplers"));
        var matrices = json.getAsJsonArray("uniforms");
        assertEquals(2, matrices.size());
        for (int i = 0; i < matrices.size(); i++) {
            var matrix = matrices.get(i).getAsJsonObject();
            assertEquals(i == 0 ? "ModelViewMat" : "ProjMat", matrix.get("name").getAsString());
            assertEquals("matrix4x4", matrix.get("type").getAsString());
            assertEquals(16, matrix.get("count").getAsInt());
            assertEquals(16, matrix.getAsJsonArray("values").size());
        }
    }

    @Test
    void lineTableKeepsOriginalEndpointsAndStrokeWidths() throws IOException {
        var table = HelioliftGlyphs.table();
        String[] names = ("overview link layers star knowledge navigation status_orbit fit play pause render reset "
                + "close workbench_panels diagnostic ring immersion chart fullscreen restore locate orthographic archive mode")
                .split(" ");
        assertEquals(names.length + 4, table.height());
        var width = Pattern.compile("stroke-width=\"([.0-9]+)\"");
        var points = Pattern.compile("points=\"([^\"]+)\"");
        float[] data = table.data();
        for (int row = 0; row < names.length; row++) {
            String name = names[row];
            String svg = resource("textures/gui/star_lifter/" + name + ".svg");
            int start = row * table.width() * 4;
            var stroke = width.matcher(svg);
            assertTrue(stroke.find(), name);
            assertEquals(Float.parseFloat(stroke.group(1)) * .5f, data[start + 1], .00001f, name);
            var paths = points.matcher(svg);
            int count = 0;
            while (paths.find()) {
                var coords = paths.group(1).trim().split("[,\\s]+");
                for (int i = 0; i + 3 < coords.length; i += 2) {
                    int offset = start + 4 * ++count;
                    for (int j = 0; j < 4; j++) {
                        assertEquals(Float.parseFloat(coords[i + j]), data[offset + j], .00001f, name);
                    }
                }
            }
            assertEquals(count, data[start], name);
            assertTrue(count > 0 && count < table.width(), name);
        }
        int[] counts = {2, 1, 3, 3};
        for (int i = 0; i < counts.length; i++) {
            assertEquals(counts[i], data[(names.length + i) * table.width() * 4]);
        }
        assertFalse(HelioliftGlyphs.draw(null, "missing", 0, 0, 16, -1));
        for (String name : new String[]{"plus", "minus", "previous", "next"}) {
            assertTrue(HelioliftGlyphs.draw(null, name, 0, 0, 16, 0));
            assertTrue(HelioliftGlyphs.draw(null, name, 0, 0, 0, -1));
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
    void drawsEveryRowAndRestoresUploadState() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(64, 64, "Heliolift glyph check", 0, 0);
        try {
            assertNotEquals(0L, window);
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER) + " " + glGetString(GL_VERSION));
            int program = glCreateProgram();
            assertFalse(HelioliftGlyphs.compatible(program));
            attach(program, GL_VERTEX_SHADER, "vsh");
            attach(program, GL_FRAGMENT_SHADER, "fsh");
            glBindAttribLocation(program, 0, "Position");
            glBindAttribLocation(program, 1, "Color");
            glBindAttribLocation(program, 2, "UV0");
            glLinkProgram(program);
            assertTrue(HelioliftGlyphs.compatible(program), () -> glGetProgramInfoLog(program));
            glUseProgram(program);
            float[] identity = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
            glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false, identity);
            glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false, identity);
            glUniform1i(glGetUniformLocation(program, "Sampler0"), 0);
            int lines = glGenTextures(), prior = glGenTextures(), unpack = glGenBuffers();
            glBindTexture(GL_TEXTURE_2D, prior);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 12);
            HelioliftGlyphs.upload(lines);
            assertEquals(prior, glGetInteger(GL_TEXTURE_BINDING_2D));
            assertEquals(unpack, glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING));
            assertEquals(12, glGetInteger(GL_UNPACK_ROW_LENGTH));
            glBindTexture(GL_TEXTURE_2D, lines);
            assertEquals(0, glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL));
            glBindVertexArray(glGenVertexArrays());
            glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
            glVertexAttrib4f(1, 1, .8f, .5f, .75f);
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 2, GL_FLOAT, false, 20, 12L);
            glDisable(GL_DITHER);
            var table = HelioliftGlyphs.table();
            for (int side : new int[]{12, 24, 64}) {
                for (int row = 0; row < table.height(); row++) checkImage(table, side, row);
            }
            // A caller's sampler overrides the texture's own nearest filtering.
            var caps = GL.getCapabilities();
            if (caps.OpenGL33 || caps.GL_ARB_sampler_objects) {
                int sampler = glGenSamplers();
                try {
                    glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_LINEAR);
                    glBindSampler(0, sampler);
                    for (int row = 0; row < table.height(); row++) checkImage(table, 24, row);
                } finally {
                    glBindSampler(0, 0);
                    glDeleteSamplers(sampler);
                }
            }
            glUseProgram(0);
            glBindAttribLocation(program, 1, "UV0");
            glBindAttribLocation(program, 2, "Color");
            glLinkProgram(program);
            assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS));
            assertFalse(HelioliftGlyphs.compatible(program));
            glDeleteProgram(program);
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void attach(int program, int stage, String extension) throws IOException {
        int shader = glCreateShader(stage);
        glShaderSource(shader, resource("shaders/core/heliolift_glyph." + extension));
        glCompileShader(shader);
        assertEquals(GL_TRUE, glGetShaderi(shader, GL_COMPILE_STATUS), () -> glGetShaderInfoLog(shader));
        glAttachShader(program, shader);
        glDeleteShader(shader);
    }

    private static void checkImage(HelioliftGlyphs.Table table, int side, int row) {
        float u = row * 32;
        glBufferData(GL_ARRAY_BUFFER, new float[]{
                -1,-1,0,u,0, 1,-1,0,u+16,0, -1,1,0,u,16, 1,1,0,u+16,16
        }, GL_STREAM_DRAW);
        glViewport(0, 0, side, side);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        var pixels = ByteBuffer.allocateDirect(side * side * 4);
        glReadPixels(0, 0, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        assertEquals(255, Byte.toUnsignedInt(pixels.get(0)));
        assertEquals(204, Byte.toUnsignedInt(pixels.get(1)), 1);
        assertEquals(128, Byte.toUnsignedInt(pixels.get(2)), 1);
        int start = 4 * table.width() * row;
        float[] data = table.data();
        int smooth = 0;
        for (int i = 0; i < side * side; ++i) {
            double x = (i % side + .5) * 16 / side, y = (i / side + .5) * 16 / side;
            double d = Double.POSITIVE_INFINITY;
            for (int j = 1; j <= data[start]; j++) {
                int p = start + 4 * j;
                d = Math.min(d, java.awt.geom.Line2D.ptSegDist(
                        data[p], data[p + 1], data[p + 2], data[p + 3], x, y));
            }
            double t = Math.clamp(.5 + (d - data[start + 1]) * side / (2 * 16 * .619), 0, 1);
            int alpha = Byte.toUnsignedInt(pixels.get(i * 4 + 3));
            assertEquals(255 * .75 * (1 - t * t * (3 - 2 * t)), alpha, 1);
            if (alpha > 0 && alpha < 190) smooth++;
        }
        assertTrue(smooth > 0, "No antialiased pixels in row " + row);
    }
}
