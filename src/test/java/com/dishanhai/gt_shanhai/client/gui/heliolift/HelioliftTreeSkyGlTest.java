package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.ShaderProgramCache;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL32C.*;

class HelioliftTreeSkyGlTest {
    private static final int WIDTH = 288, HEIGHT = 160;

    private static String resource(String file) throws IOException {
        String path = "/assets/gt_shanhai/shaders/core/heliolift_" + file;
        try (var in = HelioliftTreeSkyGlTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test void treeUsesChartVerticesAndOneSceneVector() throws IOException {
        var json = JsonParser.parseString(resource("tree_sky.json")).getAsJsonObject();
        assertEquals("gt_shanhai:heliolift_chart", json.get("vertex").getAsString());
        assertEquals("gt_shanhai:heliolift_tree_sky", json.get("fragment").getAsString());
        assertEquals(JsonParser.parseString("[\"Position\",\"UV0\"]"), json.get("attributes"));
        assertEquals(0, json.getAsJsonArray("samplers").size());
        var counts = new HashMap<String, Integer>();
        for (var entry : json.getAsJsonArray("uniforms")) {
            var uniform = entry.getAsJsonObject();
            String name = uniform.get("name").getAsString();
            int count = uniform.get("count").getAsInt();
            assertNull(counts.put(name, count), name);
            assertEquals(count, uniform.getAsJsonArray("values").size(), name);
            assertEquals(name.equals("Scene") ? "float" : "matrix4x4", uniform.get("type").getAsString(), name);
        }
        assertEquals(Map.of("ModelViewMat", 16, "ProjMat", 16, "Scene", 4), counts);
        assertTrue(resource("tree_sky.fsh").stripLeading().startsWith("#version 150"));
    }

    @Test
    @EnabledIfSystemProperty(named = "gt_shanhai.test.terminalGL", matches = "true")
    void starMapMovesAndSwitchesProjectionWithoutWashingOutTheTree() throws IOException {
        HelioliftObservatoryGlTest.open();
        int program = 0, target = glGenFramebuffers(), color = glGenRenderbuffers();
        int vao = glGenVertexArrays(), buffer = glGenBuffers();
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, target);
            glBindRenderbuffer(GL_RENDERBUFFER, color);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, WIDTH, HEIGHT);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glViewport(0, 0, WIDTH, HEIGHT);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, buffer);
            // Match the chart's GUI convention: the top edge has negative V.
            glBufferData(GL_ARRAY_BUFFER, new float[]{
                    -1, -1, 0, -1.8f,  1,    1, -1, 0, 1.8f,  1,
                    -1,  1, 0, -1.8f, -1,    1,  1, 0, 1.8f, -1
            }, GL_STATIC_DRAW);
            glEnableVertexAttribArray(0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
            glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, 12L);
            program = ShaderProgramCache.graphics("heliolift_tree_sky", resource("chart.vsh"),
                    resource("tree_sky.fsh"), null, "Position", "UV0");
            glUseProgram(program);
            assertEquals(0, glGetAttribLocation(program, "Position"));
            assertEquals(1, glGetAttribLocation(program, "UV0"));
            float[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
            glUniformMatrix4fv(location(program, "ModelViewMat"), false, identity);
            glUniformMatrix4fv(location(program, "ProjMat"), false, identity);
            int scene = location(program, "Scene");
            var stars = draw(scene, 0, false, .5f, 3);
            int moving = changed(stars, draw(scene, 1.7f, false, .5f, 3));
            int switched = changed(stars, draw(scene, 0, true, .5f, 3));
            assertTrue(moving >= stars.length / 500, "Visible animation pixels: " + moving);
            assertTrue(switched >= stars.length / 100, "Projection change pixels: " + switched);
            draw(scene, 0, false, 0, 0);
            draw(scene, (float) (Math.PI * 2), true, 1, 6);
            assertArrayEquals(stars, draw(scene, 0, false, .5f, 3), "A frozen scene must be repeatable");
        } finally {
            glUseProgram(0);
            glDeleteProgram(program);
            glDeleteBuffers(buffer);
            glDeleteVertexArrays(vao);
            glDeleteRenderbuffers(color);
            glDeleteFramebuffers(target);
            HelioliftObservatoryGlTest.finish();
        }
    }

    private static int location(int program, String name) {
        int location = glGetUniformLocation(program, name);
        assertTrue(location >= 0, name);
        return location;
    }

    private static int[] draw(int scene, float angle, boolean engineering, float completion, int group) {
        glUniform4f(scene, angle, engineering ? 1 : 0, completion, group);
        glClearBufferfv(GL_COLOR, 0, new float[4]);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        int[] pixels = new int[WIDTH * HEIGHT];
        glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        assertEquals(GL_NO_ERROR, glGetError());
        // Allow isolated bright stars. Broad bright regions would compete with the labels.
        int sum = 0, bright = 0, darkest = 255, lightest = 0;
        for (int pixel : pixels) {
            assertEquals(255, pixel >>> 24, "Transparent or uncovered background");
            int luma = (54 * (pixel & 255) + 183 * (pixel >>> 8 & 255) + 19 * (pixel >>> 16 & 255)) >> 8;
            sum += luma;
            if (luma >= 96) bright++;
            darkest = Math.min(darkest, luma);
            lightest = Math.max(lightest, luma);
        }
        assertTrue(lightest - darkest >= 8, "Missing sky detail");
        assertTrue(sum < 64 * pixels.length, "Mean sky luma: " + sum / (double) pixels.length);
        assertTrue(bright < pixels.length / 20, "Bright sky pixels: " + bright);
        return pixels;
    }

    private static int changed(int[] a, int[] b) {
        int count = 0;
        for (int i = 0; i < a.length; i++) {
            for (int shift = 0; shift < 24; shift += 8) {
                if (Math.abs((a[i] >>> shift & 255) - (b[i] >>> shift & 255)) >= 3) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }
}
