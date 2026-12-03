// Author: dishanhai
package com.dishanhai.earlygenesis;

import net.minecraftforge.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL32C.*;

/** Rasterizes the packaged SVG mesh and screen shader at the current physical framebuffer size. */
final class EarlyGenesisPass implements AutoCloseable {
    private final GLCapabilities capabilities = GL.getCapabilities();
    private final long started;
    private final int screen, mark, vao, mesh, count;
    private final int screenFrame, screenMotion, gauge, gaugeTime, effects;
    private final int markFrame, markMotion, markEnergy;
    private final EarlyGenesisText font;
    private long nextSample;
    private float fraction = -1;
    private String stage = "";

    EarlyGenesisPass(long started) throws IOException {
        this.started = started;
        float[] vertices;
        try (var input = new DataInputStream(resource("mark.bin"))) {
            vertices = new float[input.readInt()];
            for (int i = 0; i < vertices.length; i++) vertices[i] = input.readFloat();
        }
        count = vertices.length / 8;
        screen = program(source("screen.vsh"), source("screen.fsh"));
        mark = program(source("mark.vsh"), source("mark.fsh"), "Position", "Edge", "Color");
        screenFrame = glGetUniformLocation(screen, "Frame");
        screenMotion = glGetUniformLocation(screen, "Motion");
        gauge = glGetUniformLocation(screen, "Gauge");
        gaugeTime = glGetUniformLocation(screen, "GaugeTime");
        effects = glGetUniformLocation(screen, "Effects");
        markFrame = glGetUniformLocation(mark, "MarkFrame");
        markMotion = glGetUniformLocation(mark, "MarkMotion");
        markEnergy = glGetUniformLocation(mark, "MarkEnergy");
        vao = glGenVertexArrays();
        mesh = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, mesh);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
        attribute(0, 3, 8, 0);
        attribute(1, 3, 8, 3);
        attribute(2, 2, 8, 6);
        font = new EarlyGenesisText();
    }

    GLCapabilities capabilities() { return capabilities; }
    String title() { return font.title; }

    void draw(int width, int height, long now, boolean reduced) {
        if (now >= nextSample) sample(now);
        float seconds = reduced ? 0 : (now - started) * 1e-9f;
        float construction = reduced ? 1 : Math.min(1, seconds / .95f);
        int shorter = Math.min(width, height);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glBindVertexArray(vao);
        glUseProgram(screen);
        glUniform4f(screenFrame, 0, 0, width, height);
        glUniform4f(screenMotion, seconds, 1, construction, 1);
        glUniform4f(effects, 1, 0, 0, 0);
        float barWidth = Math.min(width * .82f, shorter * .8f);
        glUniform4f(gauge, (width - barWidth) * .5f, height * .14f, barWidth, fraction);
        glUniform1f(gaugeTime, reduced ? -1 : seconds);
        glDrawArrays(GL_TRIANGLES, 0, 3);

        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        int view = Math.max(1, Math.round(shorter * .63f));
        glViewport((width - view) / 2, Math.round(height * .66f) - view / 2, view, view);
        glUseProgram(mark);
        glUniform3f(markFrame, view, view, view * .94f);
        glUniform4f(markMotion, construction, seconds, 0, 1);
        glUniform1f(markEnergy, reduced ? 0 : .35f + .65f * Math.max(0, fraction));
        glDrawArrays(GL_TRIANGLES, 0, count);
        glViewport(0, 0, width, height);
        font.draw(width, height, construction, stage);
    }

    private void sample(long now) {
        nextSample = now + 160_000_000L;
        var meters = StartupNotificationManager.getCurrentProgress();
        fraction = -1;
        stage = "";
        for (var meter : meters) {
            if (meter.label() != null) stage = meter.label().getText();
            if (meter.steps() > 0 && meter.current() < meter.steps()) {
                fraction = Math.clamp((float) meter.current() / meter.steps(), 0, .999f);
                stage += "   " + Math.max(0, meter.current()) + " / " + meter.steps();
                break;
            }
        }
    }

    static InputStream resource(String name) throws IOException {
        var input = EarlyGenesisPass.class.getResourceAsStream("/early_genesis/" + name);
        if (input == null) throw new IOException("Missing Forge Genesis asset " + name);
        return input;
    }

    static String palette() throws IOException { return source("palette.glsl"); }

    private static String source(String name) throws IOException {
        try (var input = resource(name)) { return new String(input.readAllBytes(), StandardCharsets.UTF_8); }
    }

    static void attribute(int index, int components, int stride, int offset) {
        glVertexAttribPointer(index, components, GL_FLOAT, false, stride * Float.BYTES, (long) offset * Float.BYTES);
        glEnableVertexAttribArray(index);
    }

    static int program(String vertex, String fragment, String... inputs) {
        int vert = shader(GL_VERTEX_SHADER, vertex);
        try {
            int frag = shader(GL_FRAGMENT_SHADER, fragment);
            try {
                int result = glCreateProgram();
                glAttachShader(result, vert);
                glAttachShader(result, frag);
                for (int i = 0; i < inputs.length; i++) glBindAttribLocation(result, i, inputs[i]);
                glLinkProgram(result);
                if (glGetProgrami(result, GL_LINK_STATUS) == GL_TRUE) return result;
                String message = glGetProgramInfoLog(result);
                glDeleteProgram(result);
                throw new IllegalStateException(message);
            } finally { glDeleteShader(frag); }
        } finally { glDeleteShader(vert); }
    }

    private static int shader(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_TRUE) return shader;
        String message = glGetShaderInfoLog(shader);
        glDeleteShader(shader);
        throw new IllegalStateException(message);
    }

    @Override public void close() {
        glUseProgram(0);
        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, 0);
        glDisable(GL_BLEND);
        font.close();
        glDeleteBuffers(mesh);
        glDeleteVertexArrays(vao);
        glDeleteProgram(mark);
        glDeleteProgram(screen);
    }
}
