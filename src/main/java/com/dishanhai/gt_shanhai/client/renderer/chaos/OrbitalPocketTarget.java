// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterRefraction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL30.*;

/** Shared linear radiance for one projected domain. Only its scissored area is cleared. */
final class OrbitalPocketTarget implements AutoCloseable {
    private static final float[] CLEAR = {0, 0, 0, 0};
    private int framebuffer, color, width, height, depth;
    private boolean complete;

    static boolean snapshot(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance pocket,
                            ShaderInstance... layers) {
        try (var profile = StarLifterProfile.begin("Chaos.PocketUniverse.SceneSnapshot", true)) {
            boolean sampled = StarLifterRefraction.sampleNativeRegion(world, region.left(), region.bottom(),
                    region.right(), region.top(), pocket, layers);
            if (sampled) StarLifterProfile.draw(profile, 0, 0, 0);
            return sampled;
        }
    }

    boolean bind(RenderTarget world, OrbitalUniverse.ScreenRegion region, int worldFramebuffer, boolean sceneDepth) {
        int w = world.viewWidth, h = world.viewHeight;
        if (framebuffer == 0 || width != w || height != h) allocate(w, h);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        int attachment = sceneDepth ? world.getDepthTextureId() : 0;
        if (depth != attachment) {
            depth = attachment;
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
            complete = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
        }
        if (!complete) {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, worldFramebuffer);
            return false;
        }
        // Snapshotting is done first. Preserve a compatibility renderer's scissor when clearing.
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        int[] previous = scissor ? new int[4] : null;
        if (scissor) glGetIntegerv(GL_SCISSOR_BOX, previous);
        RenderSystem.enableScissor(region.left(), region.bottom(), region.right() - region.left(),
                region.top() - region.bottom());
        glClearBufferfv(GL_COLOR, 0, CLEAR);
        if (scissor) RenderSystem.enableScissor(previous[0], previous[1], previous[2], previous[3]);
        else RenderSystem.disableScissor();
        return true;
    }

    void finish(int worldFramebuffer) {
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, worldFramebuffer);
        RenderSystem.enableDepthTest();
    }

    void background(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance shader, Matrix4f clip,
                    Matrix4f inverse, float radius, float seed, boolean sceneDepth) {
        try (var profile = StarLifterProfile.begin("Chaos.PocketUniverse.DeepSpace", true)) {
            configure(world, region, shader, clip, inverse, radius, seed, sceneDepth, 0, false);
            shader.setSampler("PocketColor", 0);
            RenderSystem.disableDepthTest();
            try {
                OrbitalUniverse.drawFieldQuad(shader, true, true);
            } finally {
                RenderSystem.enableDepthTest();
            }
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    void composite(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance shader, Matrix4f clip,
                   Matrix4f inverse, float radius, float seed, boolean sceneDepth, boolean bloom, boolean staged) {
        try (var profile = StarLifterProfile.begin("Chaos.PocketUniverse.Composite", true)) {
            configure(world, region, shader, clip, inverse, radius, seed, sceneDepth, staged ? 1 : 2, bloom && staged);
            shader.setSampler("PocketColor", staged ? color : 0);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            try {
                OrbitalUniverse.drawFieldQuad(shader, true, false);
            } finally {
                RenderSystem.depthMask(false);
            }
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private static void configure(RenderTarget world, OrbitalUniverse.ScreenRegion region, ShaderInstance shader,
                                  Matrix4f clip, Matrix4f inverse, float radius, float seed, boolean sceneDepth,
                                  int mode, boolean bloom) {
        region.configure(world, shader, clip, inverse);
        shader.safeGetUniform("PocketRadius").set(radius);
        shader.safeGetUniform("Seed").set(seed);
        shader.safeGetUniform("PocketMode").set(mode);
        shader.safeGetUniform("HasSceneDepth").set(sceneDepth ? 1 : 0);
        shader.safeGetUniform("PocketBloom").set(bloom ? 1 : 0);
    }

    private void allocate(int w, int h) {
        close();
        width = w;
        height = h;
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var unpack = new TextureUnpack2D();
             var profile = StarLifterProfile.begin("Chaos.PocketUniverse.Allocation", false)) {
            color = GlStateManager._genTexture();
            RenderSystem.bindTexture(color);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_FLOAT, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            framebuffer = glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
            complete = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
            StarLifterProfile.draw(profile, 0, 0, width * height * 8);
        } finally {
            RenderSystem.bindTexture(previousTexture);
        }
    }

    @Override
    public void close() {
        if (color != 0) GlStateManager._deleteTexture(color);
        if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
        framebuffer = color = depth = 0;
        complete = false;
    }
}
