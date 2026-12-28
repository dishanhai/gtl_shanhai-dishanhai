package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import org.lwjgl.opengl.GL;

import java.util.Arrays;

import static org.lwjgl.opengl.GL32C.*;
import static org.lwjgl.opengl.GL33C.GL_SAMPLER_BINDING;
import static org.lwjgl.opengl.GL33C.glBindSampler;

/** Native-pixel depth/colour target. Only the six highlight levels run below the viewport resolution. */
final class HelioliftFramebuffer implements AutoCloseable {
    static final int LEVELS = 6;
    private static final float[] TRANSPARENT = {0, 0, 0, 0};
    private static final float[] FAR = {1, 1, 1, 1};
    private final int[] buffers = new int[LEVELS + 2];
    private final int[] textures = new int[LEVELS + 1];
    private final int[] bounds = new int[4], scissor = new int[4];
    private int samples, depth, shellBuffer, shellColor;
    private int width, height;
    private boolean embedded;
    private int worldSamples = -1;

    void begin(int w, int h, boolean overlay, boolean retainDepth) {
        if (width != w || height != h || embedded != overlay) resize(w, h, overlay);
        glBindFramebuffer(GL_FRAMEBUFFER, buffers[0]);
        glViewport(0, 0, w, h);
        glClearBufferfv(GL_COLOR, 0, TRANSPARENT);
        if (!retainDepth) glClearBufferfv(GL_DEPTH, 0, FAR);
    }

    private static void check() {
        int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
        if (status != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete heliolift HDR target: 0x" + Integer.toHexString(status));
        }
    }

    private void resize(int w, int h, boolean overlay) {
        int limit = Math.min(glGetInteger(GL_MAX_RENDERBUFFER_SIZE), glGetInteger(GL_MAX_TEXTURE_SIZE));
        if (Math.min(w, h) < 1 || Math.max(w, h) > limit || glGetInteger(GL_MAX_SAMPLES) < 4 ||
                glGetInteger(GL_MAX_COLOR_TEXTURE_SAMPLES) < 4) {
            throw new IllegalStateException("Cannot create " + w + "x" + h + " 4x MSAA heliolift target");
        }
        close();
        try (var ignored = new TextureUnpack2D()) {
            allocateHighlights(w, h);
            glBindFramebuffer(GL_FRAMEBUFFER, buffers[0]);
            glBindTexture(GL_TEXTURE_2D_MULTISAMPLE, samples = glGenTextures());
            // The workbench adds the star over a separate sky. Match the resolved HDR precision
            // there, retaining all four coverage samples. Full-screen studies also accumulate the
            // stellar background and keep their original full-precision reference path.
            int format = overlay ? GL_RGBA16F : GL_RGBA32F;
            glTexImage2DMultisample(GL_TEXTURE_2D_MULTISAMPLE, 4, format, w, h, true);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D_MULTISAMPLE, samples, 0);
            glBindRenderbuffer(GL_RENDERBUFFER, depth = glGenRenderbuffers());
            glRenderbufferStorageMultisample(GL_RENDERBUFFER, 4, GL_DEPTH_COMPONENT24, w, h);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
            check();
            embedded = overlay;
        }
    }

    private void allocateHighlights(int w, int h) {
        glGenFramebuffers(buffers);
        glGenTextures(textures);
        for (int i = 0; i < textures.length; i++) {
            glBindFramebuffer(GL_FRAMEBUFFER, buffers[i + 1]);
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, Math.max(1, w >> i), Math.max(1, h >> i), 0,
                    GL_RGBA, GL_HALF_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[i], 0);
            check();
        }
        width = w;
        height = h;
    }

    /**
     * Borrow this frame's actual depth attachment. Terrain already drawn masks the assembly;
     * the same samples then mask later world geometry. Never clear, copy or own the level depth.
     */
    boolean beginWorld(Scope scope) {
        int[] view = scope.viewport;
        if (scope.draw == 0 || view[0] < 0 || view[1] < 0 || view[2] <= 0 || view[3] <= 0 ||
                glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE ||
                glGetInteger(GL_DRAW_BUFFER0) == GL_NONE) return false;
        int kind = glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        if (kind != GL_TEXTURE && kind != GL_RENDERBUFFER) return false;
        int id = glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        int level = kind == GL_TEXTURE ? glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,
                GL_DEPTH_ATTACHMENT, GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL) : 0;
        int count = glGetInteger(GL_SAMPLES);
        int w = view[0] + view[2], h = view[1] + view[3];
        if (width != w || height != h || count != worldSamples) {
            close();
            try (var ignored = new TextureUnpack2D()) {
                allocateHighlights(w, h);
                if (count > 0) {
                    glBindFramebuffer(GL_FRAMEBUFFER, buffers[0]);
                    glBindRenderbuffer(GL_RENDERBUFFER, shellColor = glGenRenderbuffers());
                    glRenderbufferStorageMultisample(GL_RENDERBUFFER, count, GL_RGBA16F, width, height);
                    glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, shellColor);
                    check();
                }
                worldSamples = count;
            }
        }
        bindWorld();
        if (kind == GL_TEXTURE) glFramebufferTexture(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, id, level);
        else glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, id);
        // A level may switch between targets with different depth layouts during a frame.
        // A borrowed attachment that cannot pair with our colour target is temporary.
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, 0);
            return false;
        }
        glClearBufferfv(GL_COLOR, 0, TRANSPARENT);
        glViewport(view[0], view[1], view[2], view[3]);
        return true;
    }

    void bindWorld() {
        glBindFramebuffer(GL_FRAMEBUFFER, buffers[worldSamples > 0 ? 0 : 1]);
    }

    void endWorld() {
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, 0);
        if (worldSamples > 0) {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, buffers[1]);
            copyColor();
        }
    }

    void composeWorld(Scope scope, HelioliftLens lens) {
        // Six downsample stages plus the final tent filter. Do not pay for 24 HDR taps per
        // background pixel when the station occupies a small part of a distant view.
        lens.compositeBounds(scope.viewport, bounds, 4 << LEVELS);
        glGetIntegerv(GL_SCISSOR_BOX, scissor);
        glEnable(GL_SCISSOR_TEST);
        try {
            glScissor(bounds[0], bounds[1], bounds[2], bounds[3]);
            compose(scope.draw, 0, 0, true);
        } finally {
            glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        }
    }

    /** Retain only resolved shell radiance. Its per-sample depth stays in the main target. */
    void storeShell() {
        if (shellBuffer == 0) {
            glBindFramebuffer(GL_FRAMEBUFFER, shellBuffer = glGenFramebuffers());
            glBindRenderbuffer(GL_RENDERBUFFER, shellColor = glGenRenderbuffers());
            glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA16F, width, height);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, shellColor);
            check();
            glBindFramebuffer(GL_READ_FRAMEBUFFER, buffers[0]);
        } else {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, shellBuffer);
        }
        copyColor();
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, buffers[0]);
        glClearBufferfv(GL_COLOR, 0, TRANSPARENT);
    }

    private void copyColor() {
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
    }

    void resolve(boolean includeShell) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, buffers[1]);
        if (includeShell) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, shellBuffer);
            copyColor();
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE);
        }
        glBindTexture(GL_TEXTURE_2D_MULTISAMPLE, samples);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        if (includeShell) glDisable(GL_BLEND);
    }

    /** Reuse the scene's actual (including cached) depth samples without modifying the resolved image. */
    void probe(int x, int y, int radius, int columns, int rows) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, buffers[0]);
        glViewport(0, 0, width, height);
        int left = Math.floorDiv((x - radius) * width, columns);
        int right = Math.ceilDiv((x + radius + 1) * width, columns);
        int top = Math.floorDiv((y - radius) * height, rows);
        int bottom = Math.ceilDiv((y + radius + 1) * height, rows);
        glScissor(left, height - bottom, right - left, bottom - top);
    }

    void downsample(int delta, int threshold) {
        int w = width, h = height;
        for (int i = 0; i < LEVELS; i++) {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, buffers[i + 2]);
            glBindTexture(GL_TEXTURE_2D, textures[i]);
            glUniform2f(delta, .96f / w, .96f / h);
            glUniform1f(threshold, i == 0 ? 1 : 0);
            w = Math.max(1, w >> 1);
            h = Math.max(1, h >> 1);
            glViewport(0, 0, w, h);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
    }

    void compose(int destination, int x, int y, boolean overlay) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, destination);
        glViewport(x, y, width, height);
        for (int i = 0; i < textures.length; i++) {
            glActiveTexture(GL_TEXTURE0 + i);
            glBindTexture(GL_TEXTURE_2D, textures[i]);
        }
        if (overlay) {
            glEnable(GL_BLEND);
            if (worldSamples >= 0) glBlendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
            else glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        }
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    @Override public void close() {
        glDeleteRenderbuffers(shellColor);
        glDeleteFramebuffers(shellBuffer);
        glDeleteRenderbuffers(depth);
        glDeleteTextures(samples);
        glDeleteTextures(textures);
        glDeleteFramebuffers(buffers);
        shellColor = shellBuffer = depth = samples = 0;
        Arrays.fill(textures, 0);
        Arrays.fill(buffers, 0);
        width = height = 0;
        worldSamples = -1;
    }

    /**
     * This pass never calls RenderSystem between capture and restoration. Restore actual bindings
     * (including samplers and the separate read FBO) without changing the game's state caches.
     */
    static final class Scope implements AutoCloseable {
        private static final int[] FLAGS = {GL_SCISSOR_TEST, GL_BLEND, GL_CULL_FACE, GL_STENCIL_TEST,
                GL_FRAMEBUFFER_SRGB, GL_SAMPLE_ALPHA_TO_COVERAGE, GL_SAMPLE_COVERAGE, GL_SAMPLE_MASK,
                GL_POLYGON_OFFSET_FILL, GL_COLOR_LOGIC_OP, GL_DEPTH_TEST, GL_MULTISAMPLE, GL_PROGRAM_POINT_SIZE};
        private final boolean[] flags = new boolean[FLAGS.length];
        final int[] viewport = new int[4];
        private final int[] mask = new int[4];
        private final int[] bound = new int[LEVELS + 1], samplers = new int[LEVELS + 1];
        private final double[] range = new double[2];
        private final boolean supportsSamplers = GL.getCapabilities().glBindSampler != 0;
        private final boolean write = glGetBoolean(GL_DEPTH_WRITEMASK);
        private final int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        final int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        private final int renderbuffer = glGetInteger(GL_RENDERBUFFER_BINDING);
        private final int program = glGetInteger(GL_CURRENT_PROGRAM), active = glGetInteger(GL_ACTIVE_TEXTURE);
        final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        private final int vbo = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        private final int depth = glGetInteger(GL_DEPTH_FUNC), front = glGetInteger(GL_FRONT_FACE);
        private final int face = glGetInteger(GL_CULL_FACE_MODE), volume, msaa;
        private final int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        private final int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        private final int eq = glGetInteger(GL_BLEND_EQUATION_RGB), eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA);

        Scope() {
            glGetIntegerv(GL_VIEWPORT, viewport);
            glGetIntegerv(GL_COLOR_WRITEMASK, mask);
            glGetDoublev(GL_DEPTH_RANGE, range);
            for (int i = 0; i < FLAGS.length; i++) {
                flags[i] = glIsEnabled(FLAGS[i]);
                glDisable(FLAGS[i]);
            }
            for (int i = bound.length - 1; i >= 0; i--) {
                glActiveTexture(GL_TEXTURE0 + i);
                bound[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
                if (supportsSamplers) {
                    samplers[i] = glGetInteger(GL_SAMPLER_BINDING);
                    if (samplers[i] != 0) glBindSampler(i, 0);
                }
            }
            volume = glGetInteger(GL_TEXTURE_BINDING_3D);
            msaa = glGetInteger(GL_TEXTURE_BINDING_2D_MULTISAMPLE);
            glEnable(GL_MULTISAMPLE);
            glEnable(GL_PROGRAM_POINT_SIZE);
            glColorMask(true, true, true, true);
            glFrontFace(GL_CCW);
            glDepthMask(true);
            glDepthRange(0, 1);
            glDepthFunc(GL_LEQUAL);
            glBlendEquation(GL_FUNC_ADD);
        }

        @Override public void close() {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindRenderbuffer(GL_RENDERBUFFER, renderbuffer);
            glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            for (int i = bound.length - 1; i >= 0; i--) {
                glActiveTexture(GL_TEXTURE0 + i);
                glBindTexture(GL_TEXTURE_2D, bound[i]);
                if (samplers[i] != 0) glBindSampler(i, samplers[i]);
            }
            glBindTexture(GL_TEXTURE_3D, volume);
            glBindTexture(GL_TEXTURE_2D_MULTISAMPLE, msaa);
            glActiveTexture(active);
            glColorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
            glBlendEquationSeparate(eq, eqA);
            glBlendFuncSeparate(src, dst, srcA, dstA);
            glCullFace(face);
            glFrontFace(front);
            glDepthMask(write);
            glDepthRange(range[0], range[1]);
            glDepthFunc(depth);
            for (int i = 0; i < FLAGS.length; i++) {
                if (flags[i]) glEnable(FLAGS[i]); else glDisable(FLAGS[i]);
            }
        }
    }
}
