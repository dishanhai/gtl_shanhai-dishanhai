// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterRefraction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL30.*;

/** Linear radiance and premultiplied optical coverage on top of the host's opaque depth. */
final class OrbitalHdr {
    private static final float[] CLEAR = {0, 0, 0, 0};
    private static ShaderInstance shader;
    private static VertexBuffer quad;
    private static int fxFbo, fxColor, sceneFbo, sceneColor, glowFbo, glowColor, width, height, sourceDepth;
    private static boolean complete;

    private OrbitalHdr() {}

    static void shader(ShaderInstance loaded) { shader = loaded; }
    static boolean active() { return fxFbo != 0 && glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) == fxFbo; }

    static boolean begin(RenderTarget world) {
        if (shader == null || world.getDepthTextureId() <= 0 || world.width != world.viewWidth
                || world.height != world.viewHeight || glIsEnabled(GL_SCISSOR_TEST)
                || world.frameBufferId != glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) || glGetInteger(GL_SAMPLES) > 1
                || glIsEnabled(GL_FRAMEBUFFER_SRGB)) return false;
        if (width != world.width || height != world.height || sourceDepth != world.getDepthTextureId()) {
            try {
                allocate(world);
            } finally {
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
            }
        }
        if (!complete) return false;
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fxFbo);
        glClearBufferfv(GL_COLOR, 0, CLEAR);
        return true;
    }

    private static void allocate(RenderTarget world) {
        close();
        width = world.width;
        height = world.height;
        sourceDepth = world.getDepthTextureId();
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var unpack = new TextureUnpack2D();
             var profile = StarLifterProfile.begin("Chaos.Hdr.Allocation", false)) {
            RenderSystem.bindTexture(world.getColorTextureId());
            int format = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
            if (format != GL_RGBA8 && format != GL_RGBA) return;
            fxColor = texture(GL_RGBA16F, GL_FLOAT);
            sceneColor = texture(GL_RGBA8, GL_UNSIGNED_BYTE);
            sceneFbo = framebuffer(sceneColor);
            boolean sceneComplete = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
            fxFbo = framebuffer(fxColor);
            // Keep the host's depth authoritative, including its stencil configuration if present.
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, sourceDepth, 0);
            complete = sceneComplete && glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
            StarLifterProfile.draw(profile, 0, 0, Math.multiplyExact(Math.multiplyExact(width, height), 12));
        } finally {
            RenderSystem.bindTexture(previousTexture);
        }
    }

    private static int framebuffer(int color) {
        int fbo = glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        return fbo;
    }

    private static int texture(int format, int type) {
        int name = GlStateManager._genTexture();
        RenderSystem.bindTexture(name);
        glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, GL_RGBA, type, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return name;
    }

    static void composite(RenderTarget world, boolean bloom) {
        composite(world, bloom, 0);
    }

    // Production uses the sum. The driver can preserve one of the identical linear kernels for inspection.
    static void composite(RenderTarget world, boolean bloom, int kernel) {
        int previousRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        RenderSystem.activeTexture(GL_TEXTURE0);
        int previousScene = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0 + 1);
        int previousFx = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0 + 2);
        int previousDepth = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0 + 3);
        int previousGlow = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, sceneFbo);
            glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
            restoreWorld(world);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            if (quad == null) {
                var builder = new BufferBuilder(128);
                builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                builder.vertex(-1, -1, 0).endVertex();
                builder.vertex(1, -1, 0).endVertex();
                builder.vertex(1, 1, 0).endVertex();
                builder.vertex(-1, 1, 0).endVertex();
                quad = new VertexBuffer(VertexBuffer.Usage.STATIC);
                quad.bind();
                quad.upload(builder.end());
            }
            shader.setSampler("SceneColor", sceneColor);
            shader.setSampler("EffectColor", fxColor);
            quad.bind();
            if (bloom) {
                try (var profile = StarLifterProfile.begin("Chaos.Hdr.Bloom", true)) {
                    bloom = StarLifterRefraction.sampleDepthRegion(world, 0, 0, width, height, shader);
                    if (bloom && glowFbo == 0) {
                        try (var unpack = new TextureUnpack2D()) {
                            glowColor = texture(GL_RGBA16F, GL_FLOAT);
                            glowFbo = framebuffer(glowColor);
                            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                                glDeleteFramebuffers(glowFbo);
                                GlStateManager._deleteTexture(glowColor);
                                glowFbo = glowColor = 0;
                            }
                        }
                    }
                    bloom &= glowFbo != 0;
                    if (bloom) {
                        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, glowFbo);
                        shader.setSampler("GlowColor", fxColor);
                        overwrite(kernel == 0 ? 6 : kernel);
                        StarLifterProfile.draw(profile, 1, 4, 0);
                    }
                }
                restoreWorld(world);
            }
            try (var profile = StarLifterProfile.begin("Chaos.Hdr.Composite", true)) {
                shader.setSampler("GlowColor", bloom ? glowColor : fxColor);
                overwrite(bloom ? 1 : 0);
                StarLifterProfile.draw(profile, 1, 4, 0);
            }
        } finally {
            VertexBuffer.unbind();
            restoreWorld(world);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, previousRead);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.activeTexture(GL_TEXTURE0 + 3);
            RenderSystem.bindTexture(previousGlow);
            RenderSystem.activeTexture(GL_TEXTURE0 + 2);
            RenderSystem.bindTexture(previousDepth);
            RenderSystem.activeTexture(GL_TEXTURE0 + 1);
            RenderSystem.bindTexture(previousFx);
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(previousScene);
            RenderSystem.activeTexture(unit);
        }
    }

    private static void overwrite(int mode) {
        shader.safeGetUniform("Bloom").set(mode);
        shader.apply();
        try {
            RenderSystem.disableBlend();
            quad.draw();
        } finally {
            shader.clear();
        }
    }

    static void restoreWorld(RenderTarget world) {
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
    }

    static int target() { return fxFbo; }
    static int glowTarget() { return glowFbo; }

    static void close() {
        if (quad != null) quad.close();
        quad = null;
        if (fxColor != 0) GlStateManager._deleteTexture(fxColor);
        if (sceneColor != 0) GlStateManager._deleteTexture(sceneColor);
        if (glowColor != 0) GlStateManager._deleteTexture(glowColor);
        if (fxFbo != 0) glDeleteFramebuffers(fxFbo);
        if (sceneFbo != 0) glDeleteFramebuffers(sceneFbo);
        if (glowFbo != 0) glDeleteFramebuffers(glowFbo);
        fxFbo = fxColor = sceneFbo = sceneColor = glowFbo = glowColor = width = height = sourceDepth = 0;
        complete = false;
    }
}
