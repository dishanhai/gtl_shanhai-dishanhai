package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL;

import java.io.IOException;

import static org.lwjgl.opengl.ARBDirectStateAccess.GL_TEXTURE_TARGET;
import static org.lwjgl.opengl.ARBDirectStateAccess.glGetTextureLevelParameteri;
import static org.lwjgl.opengl.ARBDirectStateAccess.glGetTextureParameteri;
import static org.lwjgl.opengl.ARBStencilTexturing.GL_DEPTH_STENCIL_TEXTURE_MODE;
import static org.lwjgl.opengl.GL33.*;

/** Each view borrows only its own depth. Switching from the world to the terminal must not
 * reallocate alternating full-size HDR attachments or borrow the other view's lenses. */
final class MillenniumBloom {
    static final MillenniumBloom WORLD = new MillenniumBloom();
    static final MillenniumBloom TERMINAL = new MillenniumBloom();
    private static final float[] CLEAR = new float[4];
    private static final int[] VIEWPORT = new int[4];
    private static final int[] MASK = new int[4];
    private static final int[] TEXTURES = new int[5], SAMPLERS = new int[5];
    private static ShaderInstance pass;
    private VertexBuffer triangle;
    private int width, height, depth, source, reduced, fullTarget, halfTarget, resolveTarget;
    private int wide, wideTarget;
    private boolean ready;
    final MillenniumInterference lenses = new MillenniumInterference();

    private MillenniumBloom() {}

    static boolean active() {
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        return draw != 0 && (draw == WORLD.fullTarget || draw == TERMINAL.fullTarget);
    }

    static void register(RegisterShadersEvent event) {
        pass = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_bloom"),
                    DefaultVertexFormat.POSITION), loaded -> pass = loaded);
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("Millennium bloom unavailable, retaining direct lighting", e);
        }
    }

    boolean begin(RenderTarget world) {
        if (pass == null || world.width != world.viewWidth || world.height != world.viewHeight
                || world.width < 2 || world.height < 2 || world.getDepthTextureId() <= 0
                || world.frameBufferId <= 0 || world.frameBufferId != glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)
                || glIsEnabled(GL_SCISSOR_TEST) || glIsEnabled(GL_FRAMEBUFFER_SRGB)
                || glIsEnabled(GL_STENCIL_TEST) || glGetInteger(GL_SAMPLES) > 1
                || !glGetBoolean(GL_DEPTH_WRITEMASK) || glGetInteger(GL_BLEND_EQUATION_RGB) != GL_FUNC_ADD
                || glGetInteger(GL_BLEND_EQUATION_ALPHA) != GL_FUNC_ADD) return false;
        glGetIntegerv(GL_COLOR_WRITEMASK, MASK);
        for (int enabled : MASK) if (enabled == 0) return false;
        glGetIntegerv(GL_VIEWPORT, VIEWPORT);
        if (VIEWPORT[0] != 0 || VIEWPORT[1] != 0 || VIEWPORT[2] != world.width || VIEWPORT[3] != world.height)
            return false;
        if (glGetInteger(GL_DRAW_BUFFER0) != GL_COLOR_ATTACHMENT0
                || !attachment(world, GL_COLOR_ATTACHMENT0, world.getColorTextureId())
                || !attachment(world, GL_DEPTH_ATTACHMENT, world.getDepthTextureId())) return false;
        if (width != world.width || height != world.height || depth != world.getDepthTextureId()) {
            int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
            try (var unpack = new TextureUnpack2D()) {
                close();
                width = world.width;
                height = world.height;
                depth = world.getDepthTextureId();
                RenderSystem.bindTexture(world.getColorTextureId());
                int format = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
                if (format != GL_RGBA8 && format != GL_RGBA) return false;
                source = texture(width, height);
                reduced = texture((width + 1) / 2, (height + 1) / 2);
                fullTarget = attach(source);
                halfTarget = attach(reduced);
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return false;
                // A pack may only override the original two passes. The terminal never needs this layer.
                if (this == WORLD && pass.getUniform("WideEnabled") != null) {
                    wide = texture((width + 7) / 8, (height + 7) / 8);
                    wideTarget = attach(wide);
                    if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) closeWide();
                }
                triangle = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION, out -> {
                    out.vertex(-1, -1, 0).endVertex();
                    out.vertex(3, -1, 0).endVertex();
                    out.vertex(-1, 3, 0).endVertex();
                });
                ready = true;
            } finally {
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
                RenderSystem.bindTexture(texture);
                if (!ready) close();
            }
        }
        if (!ready) return false;
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fullTarget);
        // Resizes may recreate the game's depth texture under the same GL name.
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
            close();
            return false;
        }
        glClearBufferfv(GL_COLOR, 0, CLEAR);
        return true;
    }

    private static int texture(int w, int h) {
        int id = GlStateManager._genTexture();
        RenderSystem.bindTexture(id);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, w, h, 0, GL_RGBA, GL_FLOAT, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return id;
    }

    private static int attach(int color) {
        int id = glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, id);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        return id;
    }

    private static boolean attachment(RenderTarget world, int slot, int id) {
        if (id <= 0 || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, slot,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL_TEXTURE
                || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, slot,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) != id
                || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, slot,
                GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL) != 0) return false;
        var caps = GL.getCapabilities();
        // On older GL, keep the RenderTarget's original 2D contract and the R4 copy path.
        if (!caps.OpenGL45 && !caps.GL_ARB_direct_state_access) return true;
        return glGetTextureParameteri(id, GL_TEXTURE_TARGET) == GL_TEXTURE_2D
                && glGetTextureLevelParameteri(id, 0, GL_TEXTURE_WIDTH) == world.width
                && glGetTextureLevelParameteri(id, 0, GL_TEXTURE_HEIGHT) == world.height;
    }

    // All passes need raw, nearest depth. Never change a shared texture's sampling parameters.
    private boolean canSampleDepth(RenderTarget world) {
        var caps = GL.getCapabilities();
        if ((!caps.OpenGL45 && !caps.GL_ARB_direct_state_access) || glIsEnabled(GL_SCISSOR_TEST)
                || world.getDepthTextureId() != depth || world.getColorTextureId() == depth
                || world.getColorTextureId() == source || world.getColorTextureId() == reduced
                || world.getColorTextureId() == wide) return false;
        if ((caps.OpenGL43 || caps.GL_ARB_stencil_texturing) && world.isStencilEnabled()
                && glGetTextureParameteri(depth, GL_DEPTH_STENCIL_TEXTURE_MODE) != GL_DEPTH_COMPONENT) return false;
        return glGetTextureParameteri(depth, GL_TEXTURE_BASE_LEVEL) == 0
                && glGetTextureParameteri(depth, GL_TEXTURE_COMPARE_MODE) == GL_NONE
                && glGetTextureParameteri(depth, GL_TEXTURE_SWIZZLE_R) == GL_RED
                && glGetTextureParameteri(depth, GL_TEXTURE_MIN_FILTER) == GL_NEAREST
                && glGetTextureParameteri(depth, GL_TEXTURE_MAG_FILTER) == GL_NEAREST;
    }

    void finish(RenderTarget target) {
        // The terminal shares the shader but has no world receivers.
        pass.setSampler("LocalBlocks", null);
        pass.safeGetUniform("LightCount").set(0);
        finishComposite(target, true);
    }

    void finishWorld(RenderTarget target, StarLifterRenderer.WorldView view, MillenniumLight lighting,
                     MillenniumIrradiance lights, boolean rendered) {
        lights.bind(pass, view, lighting);
        finishComposite(target, rendered);
    }

    private void finishComposite(RenderTarget target, boolean rendered) {
        try {
            resolve(target, rendered);
            lenses.resolve(target);
        } finally {
            lenses.clear();
        }
    }

    private void resolve(RenderTarget world, boolean rendered) {
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fullTarget);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean test = glIsEnabled(GL_DEPTH_TEST), write = glGetBoolean(GL_DEPTH_WRITEMASK);
        boolean blend = glIsEnabled(GL_BLEND);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        for (int i = 0; i < TEXTURES.length; i++) {
            RenderSystem.activeTexture(GL_TEXTURE0 + i);
            TEXTURES[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
            SAMPLERS[i] = glGetInteger(GL_SAMPLER_BINDING);
            glBindSampler(i, 0);
        }
        boolean borrowed = false;
        try {
            RenderSystem.activeTexture(GL_TEXTURE0);
            // Sampling a depth attachment of the active draw FBO would create feedback even with
            // writes disabled. Borrow just the scene colour on a separate, depthless draw target.
            boolean direct = false;
            if (canSampleDepth(world)) {
                if (resolveTarget == 0) resolveTarget = glGenFramebuffers();
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveTarget);
                borrowed = true;
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D,
                        world.getColorTextureId(), 0);
                direct = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
                if (direct) {
                    pass.setSampler("SceneDepth", depth);
                    pass.safeGetUniform("CopyUv").set(1f, 1f);
                } else {
                    GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
                }
            }
            boolean sampled = direct || StarLifterRefraction.sampleNativeDepthRegion(world, 0, 0, width, height, pass);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            triangle.bind();
            pass.setSampler("Radiance", source);
            pass.setSampler("Wide", source);
            boolean useWide = sampled && rendered && wideTarget != 0 && pass.getUniform("WideEnabled") != null;
            pass.safeGetUniform("WideEnabled").set(useWide ? 1 : 0);
            if (!rendered) {
                // Only surrounding surfaces are visible. No HDR emission to blur or upsample.
                if (sampled && pass.getUniform("LightCount") != null) {
                    pass.setSampler("Blur", source);
                    composite(4);
                }
                return;
            }
            if (sampled) {
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, halfTarget);
                RenderSystem.viewport(0, 0, (width + 1) / 2, (height + 1) / 2);
                pass.setSampler("Blur", source);
                composite(1);
                if (useWide) {
                    GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, wideTarget);
                    RenderSystem.viewport(0, 0, (width + 7) / 8, (height + 7) / 8);
                    pass.setSampler("Blur", reduced);
                    composite(5);
                    pass.setSampler("Wide", wide);
                }
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, direct ? resolveTarget : world.frameBufferId);
                RenderSystem.viewport(0, 0, width, height);
            } else {
                // No depth copy: resolve the premultiplied surface without spatial diffusion.
                pass.setSampler("SceneDepth", source);
            }
            pass.setSampler("Blur", sampled ? reduced : source);
            composite(sampled ? (this == TERMINAL ? 3 : 2) : 0);
        } finally {
            if (borrowed) {
                GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, resolveTarget);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, 0, 0);
            }
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, world.frameBufferId);
            RenderSystem.viewport(0, 0, width, height);
            VertexBuffer.unbind();
            if (test) RenderSystem.enableDepthTest();
            RenderSystem.depthMask(write);
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            if (blend) RenderSystem.enableBlend();
            else RenderSystem.disableBlend();
            for (int i = 0; i < TEXTURES.length; i++) {
                RenderSystem.activeTexture(GL_TEXTURE0 + i);
                RenderSystem.bindTexture(TEXTURES[i]);
                glBindSampler(i, SAMPLERS[i]);
            }
            RenderSystem.activeTexture(unit);
        }
    }

    private void composite(int mode) {
        pass.safeGetUniform("Pass").set(mode);
        try {
            pass.apply();
            if (mode == 1 || mode == 5) RenderSystem.disableBlend();
            else {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
            }
            triangle.draw();
        } finally {
            pass.clear();
        }
    }

    static void release() {
        WORLD.close();
        TERMINAL.close();
    }

    private void closeWide() {
        if (wideTarget != 0) glDeleteFramebuffers(wideTarget);
        if (wide != 0) GlStateManager._deleteTexture(wide);
        wideTarget = wide = 0;
    }

    void close() {
        closeWide();
        lenses.clear();
        if (triangle != null) triangle.close();
        triangle = null;
        if (fullTarget != 0) glDeleteFramebuffers(fullTarget);
        if (halfTarget != 0) glDeleteFramebuffers(halfTarget);
        if (resolveTarget != 0) glDeleteFramebuffers(resolveTarget);
        if (source != 0) GlStateManager._deleteTexture(source);
        if (reduced != 0) GlStateManager._deleteTexture(reduced);
        fullTarget = halfTarget = resolveTarget = source = reduced = width = height = depth = 0;
        ready = false;
    }
}
