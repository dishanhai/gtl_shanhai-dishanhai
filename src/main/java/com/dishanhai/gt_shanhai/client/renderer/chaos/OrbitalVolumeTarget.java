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
    private int gridWidth, gridHeight;
    private float gridScaleX, gridScaleY;

    private boolean integrate(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance march) {
        int oldDraw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        gridWidth = (region.right() - region.left() + 1) / 2;
        gridHeight = (region.top() - region.bottom() + 1) / 2;
        gridScaleX = (region.right() - region.left()) / (float) gridWidth;
        gridScaleY = (region.top() - region.bottom()) / (float) gridHeight;
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        int[] oldBox = scissor ? new int[4] : null;
        if (scissor) glGetIntegerv(GL_SCISSOR_BOX, oldBox);
        try {
            allocate((world.viewWidth + 1) / 2, (world.viewHeight + 1) / 2);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return false;
            RenderSystem.viewport(0, 0, gridWidth, gridHeight);
            RenderSystem.enableScissor(0, 0, gridWidth, gridHeight);
            RenderSystem.disableDepthTest();
            glClearBufferfv(GL_COLOR, 0, CLEAR);
            march.safeGetUniform("ClipRect").set(-1f, -1f, 1f, 1f);
            grid(march,region);
            OrbitalUniverse.replaceFieldQuad(march);
            return true;
        } finally {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldDraw);
            RenderSystem.viewport(0, 0, world.viewWidth, world.viewHeight);
            if (scissor) RenderSystem.enableScissor(oldBox[0], oldBox[1], oldBox[2], oldBox[3]);
            else RenderSystem.disableScissor();
            RenderSystem.enableDepthTest();
        }
    }

    private void grid(ShaderInstance shader, OrbitalUniverse.ScreenRegion region) {
        shader.safeGetUniform("VolumeGrid").set(region.left(), region.bottom(), gridScaleX, gridScaleY);
        shader.safeGetUniform("GridSize").set((float) gridWidth, (float) gridHeight);
    }

    boolean primordialGas(OrbitalCelestialFrame frame, OrbitalUniverse.ScreenRegion region, ShaderInstance shader) {
        shader.safeGetUniform("CoreLayer").set(2);
        shader.setSampler("CoreMedium", 0);
        try (var timing = StarLifterProfile.begin("Chaos.Celestial.PrimordialGasIntegral", true)) {
            if (!integrate(frame.target(),region,shader)) return false;
            StarLifterProfile.draw(timing,1,4,0);
        }
        shader.setSampler("CoreMedium", color);
        return true;
    }

    void draw(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance march, ShaderInstance resolve,
              Matrix4f clip, Matrix4f inverse, float radius, boolean pocket, boolean hasSceneDepth) {
        if (!integrate(world,region,march)) {
            region.configure(world, march, clip, inverse);
            march.safeGetUniform("VolumeGrid").set(0f, 0f, 1f, 1f);
            OrbitalUniverse.drawFieldQuad(march, true, pocket || OrbitalHdr.active());
            return;
        }
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.VolumeResolve", true)) {
            region.configure(world, resolve, clip, inverse);
            resolve.setSampler("VolumeColor", color);
            resolve.safeGetUniform("HasSceneDepth").set(hasSceneDepth ? 1 : 0);
            if (!hasSceneDepth) resolve.setSampler("SceneDepth", 0);
            grid(resolve,region);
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
