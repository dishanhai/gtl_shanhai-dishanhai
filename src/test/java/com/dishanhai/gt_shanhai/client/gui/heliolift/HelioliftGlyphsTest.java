package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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

    private static List<HelioliftLayout> drawings() {
        var layouts = new ArrayList<HelioliftLayout>();
        for (Tier tier : Tier.values()) layouts.add(HelioliftLayout.of(tier));
        layouts.add(HelioliftLayout.unified());
        layouts.add(HelioliftLayout.expanded());
        return layouts;
    }

    @Test
    void projectionMasksExactlyMatchBothAxesOfEveryBlueprint() {
        var map = HelioliftOrthography.sheet();
        int side = map.side();
        var drawings = drawings();
        assertEquals(drawings.size(), map.rows());
        assertEquals(233, side);
        var expected = new int[2 * side * side * map.rows()];
        var nearest = new int[expected.length];
        var depths = new int[expected.length];
        var counts = new int[expected.length];
        for (int sheetRow = 0; sheetRow < drawings.size(); sheetRow++) {
            var layout = drawings.get(sheetRow);
            assertEquals(sheetRow, HelioliftOrthography.row(layout));
            int size = layout.universal() ? layout.buildSize() : layout.size();
            int present = 0;
            for (int i = 0; i < size; i++) {
                int material = HelioliftMesh.id(layout.material(i));
                assertTrue(material >= 0 && material < 18);
                int bit = 1 << material;
                present |= bit;
                int x = layout.x(i) + side / 2;
                int row = sheetRow * side + side / 2;
                for (int view = 0; view < 2; view++) {
                    int y = view == 0 ? -layout.y(i) : layout.z(i);
                    int cell = (row + y) * (2 * side) + x + view * side;
                    int distance = side - (view == 0 ? layout.z(i) : layout.y(i));
                    if (counts[cell] == 0 || side - depths[cell] > distance) {
                        depths[cell] = side - distance;
                        nearest[cell] = material;
                    }
                    counts[cell]++;
                    expected[cell] |= bit;
                }
            }
            assertEquals(16, Integer.bitCount(present));
        }
        assertEquals(4 * expected.length, map.cells().length);
        for (int i = 0; i < expected.length; ++i) {
            assertEquals((float) expected[i], map.cells()[4 * i]);
            assertEquals((float) depths[i], map.cells()[4 * i + 1]);
            assertEquals((float) nearest[i], map.cells()[4 * i + 2]);
            assertEquals((float) counts[i], map.cells()[4 * i + 3]);
        }
        assertEquals(0, HelioliftInstrument.angle(0));
        assertEquals(3072, HelioliftInstrument.angle((float) (-Math.PI / 2)));
        assertEquals(0, HelioliftInstrument.angle((float) (2 * Math.PI)));
    }

    @Test
    void meterNeverRoundsTheLastUnverifiedBlockUp() {
        assertEquals(0, HelioliftInstrument.filledSegments(0, 0));
        assertEquals(0, HelioliftInstrument.filledSegments(-1, 60_662));
        assertEquals(12, HelioliftInstrument.filledSegments(30_331, 60_662));
        assertEquals(23, HelioliftInstrument.filledSegments(60_661, 60_662));
        assertEquals(24, HelioliftInstrument.filledSegments(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(24, HelioliftInstrument.filledSegments(60_663, 60_662));
    }

    @Test
    @EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
    void instrumentsLeaveTheOpticalDiscClearAndShowAllPartsAtLowResolution() throws IOException {
        assertTrue(glfwInit());
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(256, 256, "Heliolift scales", 0, 0);
        try {
            assertNotEquals(0L, window);
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            glBindVertexArray(glGenVertexArrays());
            glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 2, GL_FLOAT, false, 20, 12L);
            glDisable(GL_DITHER);
            glClearColor(0, 0, 0, 0);
            int console = instrumentProgram("instrument");
            var finder = raster(208, HelioliftInstrument.FINDER, 0, 0, 0);
            int etched = 0;
            for (int i = 0; i < 208 * 208; i++) {
                int alpha = Byte.toUnsignedInt(finder.get(i * 4 + 3));
                if (Math.hypot(i % 208 - 103.5, i / 208 - 103.5) < 104) assertEquals(0, alpha);
                if (alpha > 32) etched++;
            }
            assertTrue(etched > 100, "Finder missing");
            assertNotEquals(finder, raster(208, HelioliftInstrument.FINDER, 73, 0, 0));
            assertNotEquals(raster(40, HelioliftInstrument.GIMBAL, 0, 0, 0),
                    raster(40, HelioliftInstrument.GIMBAL, 0, 92, 54));
            assertNotEquals(raster(20, HelioliftInstrument.SOCKET, 0, 0, 255),
                    raster(20, HelioliftInstrument.SOCKET | 32, 0, 0, 255));
            assertNotEquals(raster(20, HelioliftInstrument.SOCKET, 0, 0, 255),
                    raster(20, HelioliftInstrument.SOCKET | 128, 0, 0, 255));
            for (int flags : new int[]{16, 16 | 32}) {
                int base = HelioliftInstrument.SOCKET | flags;
                var idle = raster(20, base, 0, 0, 255);
                var hover = raster(20, base | 64, 0, 0, 255);
                int centre = 4 * (10 * 20 + 10);
                assertTrue(Byte.toUnsignedInt(hover.get(centre)) > Byte.toUnsignedInt(idle.get(centre)) + 20);
                assertNotEquals(hover, raster(20, base | 64 | 128, 0, 0, 255));
            }
            verifyMeterSectors();
            glDeleteProgram(console);
            int map = instrumentProgram("section");
            assertTrue(HelioliftGlyphs.compatible(map));
            int texture = glGenTextures();
            int prior = glGetInteger(GL_TEXTURE_BINDING_2D);
            HelioliftOrthography.upload(texture, HelioliftOrthography.sheet());
            assertEquals(prior, glGetInteger(GL_TEXTURE_BINDING_2D));
            glBindTexture(GL_TEXTURE_2D, texture);
            glUniform1i(glGetUniformLocation(map, "Sampler0"), 0);
            var detail = raster(193, Tier.O.ordinal(), Tier.O.width(), HelioliftMesh.id("flare"), 0);
            var tones = new java.util.BitSet(256);
            for (int i = 0; i < 193 * 193; i++) {
                if (Byte.toUnsignedInt(detail.get(i * 4 + 3)) == 255)
                    tones.set(Byte.toUnsignedInt(detail.get(i * 4)));
            }
            assertTrue(tones.cardinality() > 48, "No surface lighting in the orthographic view");
            for (var layout : drawings()) {
                int row = HelioliftOrthography.row(layout);
                int size = layout.universal() ? layout.buildSize() : layout.size();
                if (layout.universal()) checkOuterPorts(layout);
                int present = 0;
                for (int i = 0; i < size; i++) present |= 1 << HelioliftMesh.id(layout.material(i));
                for (int id = 0; id < 18; id++) for (int view = 0; view < 4; view++) {
                    var pixels = raster(44, row, HelioliftMesh.width(layout), id, view);
                    int highlighted = 0;
                    for (int i = 0; i < 44 * 44; i++)
                        if (Byte.toUnsignedInt(pixels.get(i * 4)) > 238) highlighted++;
                    assertEquals((present & (1 << id)) != 0, highlighted > 0, row + "/" + id + "/" + view);
                }
            }
            glDeleteTextures(texture);
            glUseProgram(0);
            glDeleteProgram(map);
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            GL.setCapabilities(null);
            glfwMakeContextCurrent(0);
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    /** One pixel per block, including the shader's four cells of padding on each edge. */
    private static void checkOuterPorts(HelioliftLayout layout) {
        int width = layout.buildWidth(), side = width + 8;
        int right = side / 2 + 116;
        for (int view = 0; view < 2; view++) {
            var pixels = raster(side, HelioliftOrthography.row(layout), width, HelioliftMesh.id("port"), view);
            for (int y = 0; y < side; y++) {
                int offset = y - side / 2;
                int across = Math.abs(Math.abs(offset) - 26);
                boolean port = view == 0 ? offset == -14 || offset == -18
                        : across == 1 || across == 4 || across == 7;
                boolean lit = Byte.toUnsignedInt(pixels.get(4 * (y * side + right))) > 238;
                assertEquals(layout == HelioliftLayout.expanded() && port, lit, view + "/" + offset);
            }
        }
    }

    private static void verifyMeterSectors() {
        for (int count : new int[]{0, 1, 12, 23, 24}) {
            int side = 64;
            var pixels = raster(side, HelioliftInstrument.meterFlags(count, 24), 176, 206, 255);
            assertEquals(0, pixels.get((32 * side + 32) * 4 + 3), "Centre must stay open for text");
            for (int i = 0; i < 24; i++) {
                double angle = (i + .5) * Math.PI / 12;
                int x = (int) (32 + 30.2 * Math.sin(angle));
                int y = (int) (32 - 30.2 * Math.cos(angle));
                int pos = (y * side + x) * 4;
                assertTrue(Byte.toUnsignedInt(pixels.get(pos + 3)) > 96, "Missing sector " + i);
                assertEquals(i < count, Byte.toUnsignedInt(pixels.get(pos)) == 176, "Sector " + i + " of " + count);
            }
        }
    }

    private static int instrumentProgram(String name) throws IOException {
        var json = JsonParser.parseString(resource("shaders/core/heliolift_" + name + ".json")).getAsJsonObject();
        assertEquals("gt_shanhai:heliolift_instrument", json.get("vertex").getAsString());
        assertEquals("gt_shanhai:heliolift_" + name, json.get("fragment").getAsString());
        assertEquals(JsonParser.parseString("[\"Position\",\"Color\",\"UV0\"]"), json.get("attributes"));
        assertEquals(name.equals("section") ? 1 : 0, json.getAsJsonArray("samplers").size());
        int program = glCreateProgram();
        attachFile(program, GL_VERTEX_SHADER, "heliolift_instrument.vsh");
        attachFile(program, GL_FRAGMENT_SHADER, "heliolift_" + name + ".fsh");
        glBindAttribLocation(program, 0, "Position");
        glBindAttribLocation(program, 1, "Color");
        glBindAttribLocation(program, 2, "UV0");
        glLinkProgram(program);
        assertEquals(GL_TRUE, glGetProgrami(program, GL_LINK_STATUS), () -> glGetProgramInfoLog(program));
        glUseProgram(program);
        float[] identity = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        glUniformMatrix4fv(glGetUniformLocation(program, "ModelViewMat"), false, identity);
        glUniformMatrix4fv(glGetUniformLocation(program, "ProjMat"), false, identity);
        if (name.equals("instrument")) {
            var uniform = json.getAsJsonArray("uniforms").get(2).getAsJsonObject();
            assertEquals("MeterSegments", uniform.get("name").getAsString());
            assertEquals("float", uniform.get("type").getAsString());
            assertEquals(1, uniform.get("count").getAsInt());
            assertEquals(HelioliftInstrument.SEGMENTS, uniform.getAsJsonArray("values").get(0).getAsInt());
            int location = glGetUniformLocation(program, "MeterSegments");
            assertTrue(location >= 0);
            glUniform1f(location, HelioliftInstrument.SEGMENTS);
        }
        return program;
    }

    private static ByteBuffer raster(int side, int a, int b, int c, int d) {
        float h = side / 2f;
        glVertexAttrib4f(1, a / 255f, b / 255f, c / 255f, d / 255f);
        glBufferData(GL_ARRAY_BUFFER, new float[]{
                -1,-1,0,-h,-h, 1,-1,0,h,-h, -1,1,0,-h,h, 1,1,0,h,h
        }, GL_STREAM_DRAW);
        glViewport(0, 0, side, side);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        var pixels = ByteBuffer.allocateDirect(side * side * 4);
        glReadPixels(0, 0, side, side, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        return pixels;
    }

    private static void attach(int program, int stage, String extension) throws IOException {
        attachFile(program, stage, "heliolift_glyph." + extension);
    }

    private static void attachFile(int program, int stage, String file) throws IOException {
        int shader = glCreateShader(stage);
        glShaderSource(shader, resource("shaders/core/" + file));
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
