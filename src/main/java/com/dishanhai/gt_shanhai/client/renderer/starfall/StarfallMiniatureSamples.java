package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.client.renderer.preview.CoronaDepth;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

/** Supersample just the spear's screen rectangle, including the depth of any foreground blocks. */
final class StarfallMiniatureSamples implements AutoCloseable {
    private final Target samples = new Target();
    private final Target half = new Target();
    private final int[] viewport = new int[4];

    record Region(int x, int y, int width, int height) {
        int factor() {
            // Four samples per pixel in close-ups, sixteen for small silhouettes and inventory slots.
            int edge = Math.max(width, height);
            if (edge <= 384) return 4;
            return edge <= 1280 && (long) width * height <= 1_048_576 ? 2 : 1;
        }

        Matrix4f crop(Matrix4f projection, int w, int h) {
            return new Matrix4f().translate((w - 2f * x - width) / width, (h - 2f * y - height) / height, 0)
                    .scale((float) w / width, (float) h / height, 1f).mul(projection);
        }
    }

    static Region bounds(Matrix4f clip, int w, int h) {
        // In source units the aft exhaust reaches -42.8, the gate flash +75, the corona +/-15.
        var p = new Vector4f();
        float left = w, right = 0, bottom = h, top = 0;
        for (int i = 0; i < 8; i++) {
            clip.transform(p.set((i & 1) == 0 ? -46 : 76, (i & 2) == 0 ? -16 : 16, (i & 4) == 0 ? -16 : 16, 1));
            if (p.w <= 0 || p.z < -p.w) return null; // Near plane intersects the bounds. Draw directly.
            float x = (p.x / p.w + 1) * .5f * w, y = (p.y / p.w + 1) * .5f * h;
            left = Math.min(left, x);
            right = Math.max(right, x);
            bottom = Math.min(bottom, y);
            top = Math.max(top, y);
        }
        int x = Math.max(0, (int) Math.floor(left)), y = Math.max(0, (int) Math.floor(bottom));
        int x1 = Math.min(w, (int) Math.ceil(right)), y1 = Math.min(h, (int) Math.ceil(top));
        return x1 > x && y1 > y ? new Region(x, y, x1 - x, y1 - y) : null;
    }

    boolean draw(Matrix4f pose, Matrix4f projection, StarfallSpearOptics.Frame frame) {
        int target = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        if (target == 0 || target != Minecraft.getInstance().getMainRenderTarget().frameBufferId
                || glIsEnabled(GL_SCISSOR_TEST) || glIsEnabled(GL_STENCIL_TEST) || glGetInteger(GL_SAMPLES) > 1
                || glGetInteger(GL_DRAW_BUFFER) != GL_COLOR_ATTACHMENT0) return false;
        glGetIntegerv(GL_VIEWPORT, viewport);
        int w = viewport[2], h = viewport[3];
        Region r = bounds(new Matrix4f(projection).mul(pose), w, h);
        if (r == null || r.factor() == 1) return false;
        int depth = CoronaDepth.depthFormat(target);
        if (depth == 0) return false;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int rb = glGetInteger(GL_RENDERBUFFER_BINDING);
        int x = viewport[0] + r.x, y = viewport[1] + r.y;
        int sw = r.factor() * r.width, sh = r.factor() * r.height;
        try {
            if (!samples.ensure(sw, sh, depth) || (r.factor() == 4 && !half.ensure(sw / 2, sh / 2, 0))) return false;
            glBindFramebuffer(GL_READ_FRAMEBUFFER, target);
            if (glGetInteger(GL_READ_BUFFER) != GL_COLOR_ATTACHMENT0) return false;
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, samples.fbo);
            glBlitFramebuffer(x, y, x + r.width, y + r.height, 0, 0, sw, sh,
                    GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, GL_NEAREST);
            glViewport(0, 0, sw, sh);
            StarfallSpearRenderer.draw(pose, r.crop(projection, w, h), frame, 1f);

            glBindFramebuffer(GL_READ_FRAMEBUFFER, samples.fbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            glBlitFramebuffer(0, 0, sw, sh, x, y, x + r.width, y + r.height, GL_DEPTH_BUFFER_BIT, GL_NEAREST);
            // A linear 2:1 blit averages a 2x2 footprint. Two passes cover all sixteen subpixels.
            if (r.factor() == 4) {
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, half.fbo);
                glBlitFramebuffer(0, 0, sw, sh, 0, 0, sw / 2, sh / 2, GL_COLOR_BUFFER_BIT, GL_LINEAR);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, half.fbo);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            }
            glBlitFramebuffer(0, 0, 2 * r.width, 2 * r.height, x, y, x + r.width, y + r.height,
                    GL_COLOR_BUFFER_BIT, GL_LINEAR);
            return true;
        } finally {
            glBindRenderbuffer(GL_RENDERBUFFER, rb);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            glViewport(viewport[0], viewport[1], w, h);
        }
    }

    @Override public void close() {
        samples.close();
        half.close();
    }

    private static final class Target implements AutoCloseable {
        private int fbo, color, depth, format, width, height;

        boolean ensure(int w, int h, int depthFormat) {
            if (fbo != 0 && width >= w && height >= h && format == depthFormat) return true;
            w = Math.max(width, (w + 127) & ~127);
            h = Math.max(height, (h + 127) & ~127);
            close();
            width = w;
            height = h;
            format = depthFormat;
            fbo = glGenFramebuffers();
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            color = attach(GL_RGBA16F, GL_COLOR_ATTACHMENT0);
            if (format != 0) depth = attach(format, GL_DEPTH_ATTACHMENT);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) return true;
            close();
            return false;
        }

        private int attach(int type, int attachment) {
            int buffer = glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER, buffer);
            glRenderbufferStorage(GL_RENDERBUFFER, type, width, height);
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, attachment, GL_RENDERBUFFER, buffer);
            return buffer;
        }

        @Override public void close() {
            if (fbo != 0) glDeleteFramebuffers(fbo);
            if (color != 0) glDeleteRenderbuffers(color);
            if (depth != 0) glDeleteRenderbuffers(depth);
            fbo = color = depth = format = width = height = 0;
        }
    }
}
