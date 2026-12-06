// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL30.*;

/** Shared half-resolution optical integral, with native-resolution opaque-depth resolve. */
final class OrbitalVolumeTarget implements AutoCloseable {
    private static final float[] CLEAR = {0, 0, 0, 0};
    private int fbo, color, width, height;

    void draw(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance march, ShaderInstance resolve,
              Matrix4f clip, Matrix4f inverse, float radius, boolean pocket) {
        int oldDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int w = (region.right() - region.left() + 1) / 2;
        int h = (region.top() - region.bottom() + 1) / 2;
        float sx = (region.right() - region.left()) / (float) w;
        float sy = (region.top() - region.bottom()) / (float) h;
        boolean complete;
        try {
            allocate((world.viewWidth + 1) / 2, (world.viewHeight + 1) / 2);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            complete = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
            if (complete) {
                RenderSystem.viewport(0, 0, w, h);
                RenderSystem.disableDepthTest();
                glClearBufferfv(GL_COLOR, 0, CLEAR);
                march.safeGetUniform("ClipRect").set(-1f, -1f, 1f, 1f);
                march.safeGetUniform("VolumeGrid").set(region.left(), region.bottom(), sx, sy);
                OrbitalUniverse.drawFieldQuad(march, true, true);
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
            RenderSystem.viewport(0, 0, world.viewWidth, world.viewHeight);
            RenderSystem.enableDepthTest();
        }
        if (!complete) {
            region.configure(world, march, clip, inverse);
            march.safeGetUniform("VolumeGrid").set(0f, 0f, 1f, 1f);
            OrbitalUniverse.drawFieldQuad(march, true, pocket || OrbitalHdr.active());
            return;
        }
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.VolumeResolve", true)) {
            region.configure(world, resolve, clip, inverse);
            resolve.setSampler("VolumeColor", color);
            resolve.safeGetUniform("VolumeGrid").set(region.left(), region.bottom(), sx, sy);
            resolve.safeGetUniform("GridSize").set((float) w, (float) h);
            resolve.safeGetUniform("Radius").set(radius);
            OrbitalUniverse.drawFieldQuad(resolve, true, pocket || OrbitalHdr.active());
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private void allocate(int w, int h) {
        if (fbo != 0 && width == w && height == h) return;
        close();
        width = w;
        height = h;
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var unpack = new TextureUnpack2D();
             var profile = StarLifterProfile.begin("Chaos.Microcosm.VolumeTargetAllocation", false)) {
            color = GlStateManager._genTexture();
            RenderSystem.bindTexture(color);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            fbo = glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
            StarLifterProfile.draw(profile, 0, 0, width * height * 8);
        } finally {
            RenderSystem.bindTexture(previousTexture);
        }
    }

    @Override
    public void close() {
        if (color != 0) GlStateManager._deleteTexture(color);
        if (fbo != 0) glDeleteFramebuffers(fbo);
        color = fbo = 0;
    }
}
