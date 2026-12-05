// Author: dishanhai
package com.dishanhai.earlygenesis;

import net.minecraftforge.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryUtil;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL32C.*;

/** Rasterizes the packaged SVG mesh and screen shader at the current physical framebuffer size. */
final class EarlyGenesisPass implements AutoCloseable {
    private static final int FIRE_WIDTH = 1280, FIRE_HEIGHT = 720, FIRE_LAYERS = 3;
    private final GLCapabilities capabilities = GL.getCapabilities();
    private final long started;
    private final int screen, mark, vao, mesh, count;
    private final int screenFrame, screenMotion, gauge, gaugeTime, effects, focus;
    private final int markFrame, markMotion, markEnergy;
    private final int fireField, fireAnimation, referenceLayout;
    private final int fireGlow, fireGlowTarget, fireGlowSize, fireEmission;
    private final EarlyGenesisText font;
    private long nextSample;
    private int glowWidth, glowHeight;
    private float fraction = -1;
    private String stage = "";

    EarlyGenesisPass(long started) throws IOException {
        this.started = started;
        int stride;
        float[] vertices;
        try (var input = new DataInputStream(new BufferedInputStream(resource("mark.bin")))) {
            stride = input.readInt();
            vertices = new float[input.readInt()];
            for (int i = 0; i < vertices.length; i++) vertices[i] = input.readFloat();
        }
        count = vertices.length / stride;
        screen = program(source("screen.vsh"), source("screen.fsh"));
        mark = program(source("mark.vsh"), source("mark.fsh"), "Position", "Edge", "Color");
        screenFrame = glGetUniformLocation(screen, "Frame");
        screenMotion = glGetUniformLocation(screen, "Motion");
        gauge = glGetUniformLocation(screen, "Gauge");
        gaugeTime = glGetUniformLocation(screen, "GaugeTime");
        effects = glGetUniformLocation(screen, "Effects");
        focus = glGetUniformLocation(screen, "Focus");
        fireAnimation = glGetUniformLocation(screen, "FireAnimation");
        referenceLayout = glGetUniformLocation(screen, "ReferenceLayout");
        fireGlowSize = glGetUniformLocation(screen, "FireGlowSize");
        fireEmission = glGetUniformLocation(screen, "FireEmission");
        fireGlow = glGenTextures();
        fireGlowTarget = glGenFramebuffers();
        glUseProgram(screen);
        glUniform1i(glGetUniformLocation(screen, "FireField"), 1);
        glUniform1i(glGetUniformLocation(screen, "FireGlow"), 2);
        try (var field = resource("fire-field.bin")) {
            fireField = uploadFireField(field.readAllBytes());
        }
        markFrame = glGetUniformLocation(mark, "MarkFrame");
        markMotion = glGetUniformLocation(mark, "MarkMotion");
        markEnergy = glGetUniformLocation(mark, "MarkEnergy");
        vao = glGenVertexArrays();
        mesh = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, mesh);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
        attribute(0, 3, stride, 0);
        attribute(1, 3, stride, 3);
        attribute(2, 4, stride, 6);
        font = new EarlyGenesisText();
    }

    GLCapabilities capabilities() { return capabilities; }
    String title() { return font.title; }

    void draw(int width, int height, long now, boolean reduced, boolean minimal, boolean animateBackground,
              boolean legacyStyle, float quality, boolean nebula, boolean stardust) {
        if (now >= nextSample) sample(now);
        float seconds = reduced ? 0 : (now - started) * 1e-9f;
        float construction = reduced ? 1 : Math.min(1, seconds / .95f);
        int shorter = Math.min(width, height);
        int view = Math.max(1, Math.round(shorter * .54f));
        boolean reference = !legacyStyle && width >= 640 && width >= height * 1.4f;
        int contentLeft = reference ? Math.round(width * .105f) : 0;
        int contentWidth = reference ? Math.round(width * .32f) : width;
        float centerX = contentLeft + contentWidth * .5f;
        int left = Math.round(centerX) - view / 2;
        int bottom = Math.round(height * .635f) - view / 2;
        float markSize = shorter * .35f;
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_BLEND);
        glBindVertexArray(vao);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D_ARRAY, fireField);
        glActiveTexture(GL_TEXTURE0);
        glUseProgram(screen);
        glUniform4f(screenFrame, 0, 0, width, height);
        float detail = reduced ? 3 : quality;
        glUniform4f(screenMotion, animateBackground ? seconds : 0, 1, construction, minimal ? -1 : detail);
        glUniform1f(fireAnimation, animateBackground ? 1 : 0);
        glUniform1i(referenceLayout, reference ? 1 : 0);
        glUniform4f(effects, nebula ? 1 : 0, stardust ? 1 : 0, 1, 0);
        glUniform3f(focus, left + view * .5f, bottom + view * .5f, markSize);
        float barWidth = reference ? contentWidth : Math.min(width * .82f, shorter * .8f);
        glUniform4f(gauge, centerX - barWidth * .5f, height * .105f, barWidth, fraction);
        glUniform1f(gaugeTime, reduced ? -1 : seconds);
        if (nebula && !minimal) {
            renderFireGlow(width, height, detail >= 3 ? 6 : 4);
        } else {
            glUniform2f(fireGlowSize, 0, 0);
        }
        glDrawArrays(GL_TRIANGLES, 0, 3);

        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        if (!minimal) {
            glViewport(left, bottom, view, view);
            glUseProgram(mark);
            glUniform3f(markFrame, view, view, markSize);
            glUniform4f(markMotion, construction, seconds, 0, 1);
            glUniform1f(markEnergy, reduced ? 0 : .35f + .65f * Math.max(0, fraction));
            glDrawArrays(GL_TRIANGLES, 0, count);
        }
        glViewport(0, 0, width, height);
        font.draw(width, height, contentLeft, contentWidth, minimal ? 0 : construction, stage);
    }

    private void renderFireGlow(int width, int height, int divisor) {
        int output = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int w = Math.max(1, (width + divisor - 1) / divisor);
        int h = Math.max(1, (height + divisor - 1) / divisor);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fireGlowTarget);
        glActiveTexture(GL_TEXTURE2);
        if (glowWidth != w || glowHeight != h) {
            glBindTexture(GL_TEXTURE_2D, fireGlow);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R11F_G11F_B10F, w, h, 0, GL_RGB, GL_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 4);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, fireGlow, 0);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Incomplete Forge Genesis emblem glow framebuffer");
            }
            glowWidth = w;
            glowHeight = h;
        }
        glBindTexture(GL_TEXTURE_2D, 0);
        glViewport(0, 0, w, h);
        glUniform2f(fireGlowSize, w, h);
        glUniform1i(fireEmission, 1);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glUniform1i(fireEmission, 0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, output);
        glViewport(0, 0, width, height);
        glBindTexture(GL_TEXTURE_2D, fireGlow);
        glGenerateMipmap(GL_TEXTURE_2D);
        glActiveTexture(GL_TEXTURE0);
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

    private static int uploadFireField(byte[] records) throws IOException {
        if (records.length != FIRE_WIDTH * FIRE_HEIGHT * FIRE_LAYERS * 4) {
            throw new IOException("Invalid Forge Genesis emblem field");
        }
        var data = MemoryUtil.memAlloc(records.length);
        try {
            data.put(records).flip();
            int texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D_ARRAY, texture);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_LEVEL, 5);
            glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA8, FIRE_WIDTH, FIRE_HEIGHT, FIRE_LAYERS,
                    0, GL_RGBA, GL_UNSIGNED_BYTE, data);
            glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
            return texture;
        } finally {
            MemoryUtil.memFree(data);
        }
    }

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
        glDeleteTextures(fireField);
        glDeleteTextures(fireGlow);
        glDeleteFramebuffers(fireGlowTarget);
        glDeleteBuffers(mesh);
        glDeleteVertexArrays(vao);
        glDeleteProgram(mark);
        glDeleteProgram(screen);
    }
}
