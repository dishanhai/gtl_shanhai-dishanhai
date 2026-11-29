package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import static org.lwjgl.opengl.GL32C.*;

/** Runs inside the Minecraft overlay context, independently of game resource reloads. */
final class GenesisPass {
    private static final String ROOT = "/assets/gt_shanhai/shaders/loading/genesis/";
    private static final int STRIDE = 10;
    private static final int CAPACITY = 1 << 20;
    private static GenesisPass instance;
    private static CompletableFuture<Assets> assets;
    private final GenesisScene scene = new GenesisScene();
    private final FloatBuffer vertices;
    private final int mesh, screen, vao, vbo, target, color, depth;
    private final int meshSize, meshDepth, screenSize, screenStage, screenMotion, screenBar, gaugeTime;
    private final int mark, markVao, markVbo, markCount, markFrame, markMotion, markEnergy;
    private final int screenFx, screenPointer;
    private final int orbitOffset;
    private int targetWidth, targetHeight;
    private int vertexCount, meshDetail = -1;
    private double lastTime = Double.NaN;
    private float lastBuild, lastExit, lastEnergy;
    private double frameNanos;
    private long lastFrame;
    private int slowFrames;
    private int fastFrames;
    private int autoDetail = 1;
    private final org.lwjgl.opengl.GLCapabilities context = org.lwjgl.opengl.GL.getCapabilities();

    private GenesisPass(Assets assets) {
        screen = program(assets.screenVertex, assets.screenFragment);
        try {
            mesh = program(assets.strokeVertex, assets.strokeFragment);
        } catch (RuntimeException failure) {
            glDeleteProgram(screen);
            throw failure;
        }
        int vector = 0;
        if (assets.markVertices.length != 0) {
            try {
                vector = program(assets.markVertex, assets.markFragment);
            } catch (RuntimeException failure) {
                org.apache.logging.log4j.LogManager.getLogger("gt_shanhai:loading").warn("Genesis vector shader failed", failure);
            }
        }
        mark = vector;
        markCount = assets.markVertices.length / 8;
        markVao = mark == 0 ? 0 : glGenVertexArrays();
        markVbo = mark == 0 ? 0 : glGenBuffers();
        markFrame = mark == 0 ? -1 : glGetUniformLocation(mark, "MarkFrame");
        markMotion = mark == 0 ? -1 : glGetUniformLocation(mark, "MarkMotion");
        markEnergy = mark == 0 ? -1 : glGetUniformLocation(mark, "MarkEnergy");
        if (mark != 0) {
            glBindVertexArray(markVao);
            glBindBuffer(GL_ARRAY_BUFFER, markVbo);
            glBufferData(GL_ARRAY_BUFFER, assets.markVertices, GL_STATIC_DRAW);
            attribute(0, 3, 0, 8);
            attribute(1, 3, 3, 8);
            attribute(2, 2, 6, 8);
        }
        screenSize = glGetUniformLocation(screen, "Frame");
        screenStage = glGetUniformLocation(screen, "Stage");
        screenMotion = glGetUniformLocation(screen, "Motion");
        screenBar = glGetUniformLocation(screen, "Gauge");
        gaugeTime = glGetUniformLocation(screen, "GaugeTime");
        screenFx = glGetUniformLocation(screen, "Effects");
        screenPointer = glGetUniformLocation(screen, "Pointer");
        meshSize = glGetUniformLocation(mesh, "Size");
        meshDepth = glGetUniformLocation(mesh, "DepthOnly");
        orbitOffset = glGetUniformLocation(mesh, "PointerOffset");
        vertices = MemoryUtil.memAllocFloat(CAPACITY);
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        target = glGenFramebuffers();
        color = glGenTextures();
        depth = glGenRenderbuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        attribute(0, 3, 0, STRIDE);
        attribute(1, 3, 3, STRIDE);
        attribute(2, 4, 6, STRIDE);
        glUseProgram(screen);
        glUniform1i(glGetUniformLocation(screen, "Scene"), 0);
    }

    static void prepare(Executor executor) {
        if (assets == null) assets = CompletableFuture.supplyAsync(Assets::load, executor);
    }

    static boolean ready() { return assets != null && assets.isDone(); }
    static boolean hasMark() { return instance != null && instance.mark != 0; }

    static void draw(ShanhaiLoadingLayout.Genesis layout, int logicalWidth, int logicalHeight,
                     float build, float exit, float progress, float opacity, double time,
                     boolean still, boolean minimal, BrandMotion.Quality quality) {
        prepare(Runnable::run);
        var tier = switch (quality) {
            case FULL -> GenesisSettings.Quality.ULTRA;
            case STANDARD -> GenesisSettings.Quality.HIGH;
            case LOW, REDUCED -> GenesisSettings.Quality.LOW;
        };
        draw(layout, logicalWidth, logicalHeight, build, exit, progress, opacity, time, still, minimal,
                quality == BrandMotion.Quality.REDUCED, GenesisSettings.read(new com.google.gson.JsonObject(), tier), 0, 0, 0);
    }

    static void draw(ShanhaiLoadingLayout.Genesis layout, int logicalWidth, int logicalHeight,
                     float build, float exit, float progress, float opacity, double time, boolean still, boolean minimal,
                     boolean reduced, GenesisSettings settings, float mouseX, float mouseY, float mouseStrength) {
        try (var sample = StarLifterProfile.begin("brand.loading.genesis", true);
             var stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            int viewX = viewport.get(0), viewY = viewport.get(1), width = viewport.get(2), height = viewport.get(3);
            if (width <= 0 || height <= 0) return;
            int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            int renderbuffer = glGetInteger(GL_RENDERBUFFER_BINDING);
            int previousProgram = glGetInteger(GL_CURRENT_PROGRAM);
            int previousVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
            int previousVbo = glGetInteger(GL_ARRAY_BUFFER_BINDING);
            int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
            glActiveTexture(GL_TEXTURE0);
            int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
            boolean cull = glIsEnabled(GL_CULL_FACE), scissor = glIsEnabled(GL_SCISSOR_TEST);
            boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
            boolean depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
            int depthFunc = glGetInteger(GL_DEPTH_FUNC);
            int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
            int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
            int eq = glGetInteger(GL_BLEND_EQUATION_RGB), eqAlpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
            var mask = stack.malloc(4);
            glGetBooleanv(GL_COLOR_WRITEMASK, mask);
            try {
                if (instance != null && instance.context != org.lwjgl.opengl.GL.getCapabilities()) {
                    MemoryUtil.memFree(instance.vertices);
                    instance = null;
                }
                if (instance == null) {
                    long start = System.nanoTime();
                    try {
                        instance = new GenesisPass(assets.join());
                    } finally {
                        ShanhaiLoadingProfiler.brandMilestone("brand.loading.genesis.initialize", start, instance == null);
                    }
                }
                glDisable(GL_CULL_FACE);
                glDisable(GL_SCISSOR_TEST);
                glColorMask(true, true, true, true);
                glBlendEquation(GL_FUNC_ADD);
                glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
                instance.render(layout, logicalWidth, logicalHeight, width, height, build, exit, progress, opacity,
                        time, still, minimal, reduced, settings, mouseX, mouseY, mouseStrength, draw, viewX, viewY, stack, sample);
            } finally {
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glBindRenderbuffer(GL_RENDERBUFFER, renderbuffer);
                glViewport(viewX, viewY, width, height);
                glBindTexture(GL_TEXTURE_2D, previousTexture);
                glActiveTexture(activeTexture);
                glUseProgram(previousProgram);
                glBindVertexArray(previousVao);
                glBindBuffer(GL_ARRAY_BUFFER, previousVbo);
                glDepthFunc(depthFunc);
                glDepthMask(depthMask);
                glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
                glBlendEquationSeparate(eq, eqAlpha);
                glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
                restore(GL_CULL_FACE, cull);
                restore(GL_SCISSOR_TEST, scissor);
                restore(GL_DEPTH_TEST, depth);
                restore(GL_BLEND, blend);
            }
        }
    }

    private void render(ShanhaiLoadingLayout.Genesis layout, int logicalWidth, int logicalHeight,
                        int width, int height, float build, float exit, float progress, float opacity,
                        double time, boolean still, boolean minimal, boolean reduced, GenesisSettings settings,
                        float mouseX, float mouseY, float mouseStrength,
                        int output, int viewX, int viewY, MemoryStack stack, StarLifterProfile sample) {
        float scaleX = (float) width / logicalWidth;
        float scaleY = (float) height / logicalHeight;
        int bottom = height - Math.round(layout.stageBottom() * scaleY);
        int top = height - Math.round(layout.stageTop() * scaleY);
        int stageHeight = Math.max(1, top - bottom);
        // Match the destination's pixel grid. Scissor by compositing only this rectangle.
        int stageWidth = Math.min(width, Math.max(1, Math.round(stageHeight * 1.72f)));
        int left = (width - stageWidth) / 2;
        int detail = switch (settings.quality()) {
            case ULTRA -> 0;
            case HIGH -> 1;
            case MEDIUM -> 2;
            case LOW -> 3;
            case AUTO -> settings.adaptiveQuality() ? updateBudget() : 1;
        };
        if (reduced) detail = 3;
        double backgroundTime = settings.backgroundAnimation() ? time : 0;
        int draws = 1, uploadBytes = 0, strokeVertices = 0;
        boolean hasStage = !minimal && build > 0 && stageHeight >= 12;
        glBindVertexArray(vao);
        if (hasStage) {
            boolean resized = resize(stageWidth, stageHeight);
            if (resized) meshDetail = -1;
            boolean orbits = detail < 3 || settings.legacyStyle();
            float orbitEnergy = settings.energyHighlight() ? .70f : 0;
            if (orbits && (resized || backgroundTime != lastTime || build != lastBuild || exit != lastExit
                    || orbitEnergy != lastEnergy || detail != meshDetail)) {
                vertices.clear();
                scene.build(vertices, stageWidth, stageHeight, backgroundTime, build, exit, orbitEnergy, detail);
                vertices.flip();
                vertexCount = vertices.remaining() / STRIDE;
                glBindBuffer(GL_ARRAY_BUFFER, vbo);
                glBufferData(GL_ARRAY_BUFFER, vertices, GL_STREAM_DRAW);
                uploadBytes = vertices.remaining() * Float.BYTES;
                lastTime = backgroundTime;
                lastBuild = build;
                lastExit = exit;
                lastEnergy = orbitEnergy;
                meshDetail = detail;
            }
            glViewport(0, 0, stageWidth, stageHeight);
            glDepthMask(true);
            glClearBufferfv(GL_DEPTH, 0, stack.floats(1, 0, 0, 0));
            glClearBufferfv(GL_COLOR, 0, stack.floats(0, 0, 0, 0));
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LEQUAL);
            if (orbits) {
                glDisable(GL_BLEND);
                glUseProgram(mesh);
                glUniform2f(meshSize, stageWidth, stageHeight);
                float shift = mouseStrength * Math.min(stageWidth, stageHeight) * .006f;
                glUniform2f(orbitOffset, (mouseX - .5f) * shift, (.5f - mouseY) * shift);
                glUniform1i(meshDepth, 1);
                glColorMask(false, false, false, false);
                glDrawArrays(GL_TRIANGLES, 0, vertexCount);
                glColorMask(true, true, true, true);
                glDepthMask(false);
                glEnable(GL_BLEND);
                glUniform1i(meshDepth, 0);
                glDrawArrays(GL_TRIANGLES, 0, vertexCount);
                draws += 2;
                strokeVertices = 2 * vertexCount;
            }
            glDepthMask(false);
            glEnable(GL_BLEND);
            if (mark != 0 && !settings.legacyStyle()) {
                glUseProgram(mark);
                glBindVertexArray(markVao);
                glUniform3f(markFrame, stageWidth, stageHeight, layout.markSide(logicalWidth) * Math.min(scaleX, scaleY));
                glUniform4f(markMotion, build, (float) time, exit, settings.logoMorphing() ? 1 : 0);
                glUniform1f(markEnergy, settings.energyHighlight() && !reduced ? 1 : 0);
                glDrawArrays(GL_TRIANGLES, 0, markCount);
                draws++;
                strokeVertices += markCount;
                glBindVertexArray(vao);
            }
        }
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, output);
        glViewport(viewX, viewY, width, height);
        glDisable(GL_DEPTH_TEST);
        glDepthMask(false);
        glEnable(GL_BLEND);
        glBindTexture(GL_TEXTURE_2D, hasStage ? color : 0);
        glUseProgram(screen);
        glUniform4f(screenSize, viewX, viewY, width, height);
        glUniform4f(screenStage, left, bottom, hasStage ? stageWidth : 0, hasStage ? stageHeight : 0);
        glUniform4f(screenMotion, (float) backgroundTime, opacity, build, minimal ? -1 : detail);
        glUniform4f(screenFx, settings.nebula() ? 1 : 0, settings.stardust() ? 1 : 0,
                settings.spatialDistortion() ? 1 : 0, exit);
        glUniform3f(screenPointer, mouseX, mouseY, mouseStrength);
        glUniform4f(screenBar, layout.gaugeLeft() * scaleX, height - layout.gaugeY() * scaleY,
                layout.gaugeWidth() * scaleX, progress);
        glUniform1f(gaugeTime, still ? -1 : (float) time);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        StarLifterProfile.draw(sample, draws, strokeVertices + 3, uploadBytes);
    }

    private int updateBudget() {
        long now = System.nanoTime();
        long interval = now - lastFrame;
        lastFrame = now;
        if (interval > 250_000_000 || interval <= 0) {
            frameNanos = 0;
            slowFrames = fastFrames = 0;
            return autoDetail;
        }
        frameNanos = frameNanos == 0 ? interval : frameNanos * .91 + interval * .09;
        slowFrames = frameNanos > 25_000_000 ? slowFrames + 1 : 0;
        fastFrames = frameNanos < 18_000_000 ? fastFrames + 1 : 0;
        if (slowFrames >= 12) { autoDetail = Math.min(3, autoDetail + 1); slowFrames = 0; }
        if (fastFrames >= 60) { autoDetail = Math.max(0, autoDetail - 1); fastFrames = 0; }
        return autoDetail;
    }

    private boolean resize(int width, int height) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
        if (targetWidth == width && targetHeight == height) return false;
        glBindTexture(GL_TEXTURE_2D, color);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        glBindRenderbuffer(GL_RENDERBUFFER, depth);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height);
        glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete Universal Genesis stage framebuffer");
        }
        targetWidth = width;
        targetHeight = height;
        return true;
    }

    static void release() {
        if (instance == null) return;
        glDeleteFramebuffers(instance.target);
        glDeleteRenderbuffers(instance.depth);
        glDeleteTextures(instance.color);
        glDeleteBuffers(instance.vbo);
        glDeleteVertexArrays(instance.vao);
        glDeleteProgram(instance.mesh);
        glDeleteProgram(instance.screen);
        glDeleteProgram(instance.mark);
        glDeleteBuffers(instance.markVbo);
        glDeleteVertexArrays(instance.markVao);
        MemoryUtil.memFree(instance.vertices);
        instance = null;
    }

    private static void restore(int state, boolean enabled) {
        if (enabled) glEnable(state); else glDisable(state);
    }

    private static void attribute(int index, int length, int offset, int stride) {
        glEnableVertexAttribArray(index);
        glVertexAttribPointer(index, length, GL_FLOAT, false, stride * Float.BYTES, (long) offset * Float.BYTES);
    }

    private record Assets(String screenVertex, String screenFragment, String strokeVertex, String strokeFragment,
                          String markVertex, String markFragment, float[] markVertices) {
        private static Assets load() {
            String vertex = "", fragment = "";
            float[] geometry = {};
            try {
                vertex = source("mark.vsh");
                fragment = GenesisTheme.shader(source("mark.fsh"));
                geometry = GenesisMark.load();
            } catch (Exception | LinkageError failure) {
                org.apache.logging.log4j.LogManager.getLogger("gt_shanhai:loading").warn("Genesis SVG unavailable", failure);
            }
            try {
                return new Assets(source("screen.vsh"), GenesisTheme.shader(source("screen.fsh")),
                        source("stroke.vsh"), source("stroke.fsh"), vertex, fragment, geometry);
            } catch (IOException failure) {
                throw new IllegalStateException("Universal Genesis GLSL unavailable", failure);
            }
        }
    }

    private static String source(String name) throws IOException {
        try (var input = GenesisPass.class.getResourceAsStream(ROOT + name)) {
            if (input == null) throw new IOException(ROOT + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int shader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) != GL_FALSE) return id;
        String error = glGetShaderInfoLog(id);
        glDeleteShader(id);
        throw new IllegalStateException(error);
    }

    private static int program(String vertex, String fragment) {
        int v = shader(GL_VERTEX_SHADER, vertex), f = 0;
        try {
            f = shader(GL_FRAGMENT_SHADER, fragment);
            int id = glCreateProgram();
            glAttachShader(id, v);
            glAttachShader(id, f);
            glBindAttribLocation(id, 0, "Position");
            glBindAttribLocation(id, 1, "Edge");
            glBindAttribLocation(id, 2, "Color");
            glLinkProgram(id);
            if (glGetProgrami(id, GL_LINK_STATUS) != GL_FALSE) return id;
            String error = glGetProgramInfoLog(id);
            glDeleteProgram(id);
            throw new IllegalStateException(error);
        } finally {
            glDeleteShader(v);
            if (f != 0) glDeleteShader(f);
        }
    }
}
