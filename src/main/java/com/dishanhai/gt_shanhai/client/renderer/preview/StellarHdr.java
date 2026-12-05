package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.CompactHdrPostProcessing;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.joml.Matrix4f;

import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.*;

/** Linear preview scene and the same metering and highlight pyramid used for the compact-object effects. */
final class StellarHdr implements AutoCloseable {
    private static boolean linear;
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final float[] CLEAR = {0, 0, 0, 0};
    private final CompactHdrPostProcessing bloom;
    private float exposure = 1;
    private int highlights;
    private long bloomBytes;
    private VertexBuffer resolveQuad;

    StellarHdr(ResourceProvider resources) {
        bloom = new CompactHdrPostProcessing(extension -> {
            var path = new ResourceLocation(GTDishanhaiMod.MOD_ID, "shaders/post/bright_pass." + extension);
            try (var stream = resources.getResourceOrThrow(path).open()) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        });
    }

    static boolean linearOutput() { return linear; }

    static LinearScope beginLinear() {
        var scope = new LinearScope(linear);
        linear = true;
        return scope;
    }

    record LinearScope(boolean previous) implements AutoCloseable {
        @Override
        public void close() {
            linear = previous;
        }
    }

    static TextureTarget createTarget(int width, int height, boolean depth) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int tex = glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        TextureTarget target = null;
        try {
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            target = new TextureTarget(1, 1, depth, Minecraft.ON_OSX);
            if (width != 1 || height != 1) target.resize(width, height, Minecraft.ON_OSX);
            GlStateManager._bindTexture(target.getColorTextureId());
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_HALF_FLOAT, 0L);
            target.setFilterMode(GL_LINEAR);
            target.bindWrite(false);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Incomplete stellar HDR framebuffer");
            }
            return target;
        } catch (RuntimeException error) {
            if (target != null) target.destroyBuffers();
            throw error;
        } finally {
            GlStateManager._bindTexture(tex);
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    /** Call with depth, culling and blending disabled before using the resolve shader. */
    void prepare(TextureTarget source, float manual, double deltaSeconds, boolean automatic, boolean glow) {
        exposure = Math.clamp(bloom.adaptExposure(manual, deltaSeconds, automatic && glow), .84f * manual, 1.15f * manual);
        highlights = 0;
        if (!glow) return;
        try (var profile = StarLifterProfile.begin("StellarBloom", true); var samplers = SamplerScope.clear()) {
            highlights = bloom.draw(source.getColorTextureId(), source.width, source.height, exposure);
            if (highlights != 0) {
                bloomBytes = pyramidBytes(source.width, source.height);
                StarLifterProfile.draw(profile, 1, 3, 0);
                StarLifterProfile.framebuffer(profile);
                StarLifterProfile.backgroundStorage(profile, bloomBytes);
            }
        }
    }

    long storageBytes() { return bloomBytes; }

    private long pyramidBytes(int width, int height) {
        int w = (width + 1) / 2, h = (height + 1) / 2;
        int last = 31 - Integer.numberOfLeadingZeros(Math.max(w, h));
        int levels = Math.max(bloom.lastLevel(), last - 2);
        long bytes = 0;
        for (int i = 0; i <= levels; i++) bytes += 8L * Math.max(1, w >> i) * Math.max(1, h >> i);
        return bytes;
    }

    void configure(ShaderInstance shader, TextureTarget source) {
        shader.setSampler("Bloom", highlights == 0 ? source.getColorTextureId() : highlights);
        shader.safeGetUniform("HdrOptions").set(exposure, highlights == 0 ? 0 : .16f, bloom.lastLevel());
    }

    /** Offscreen capture resolves with exactly the terminal shader and fixed exposure. */
    void resolve(TextureTarget source, TextureTarget destination, float manual) {
        var shader = StarLifterTerminalPreview.compositeShader();
        if (shader == null) throw new IllegalStateException("Stellar resolve shader unavailable");
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4], mask = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        glGetIntegerv(GL_COLOR_WRITEMASK, mask);
        int[] clip = new int[4];
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        if (scissor) glGetIntegerv(GL_SCISSOR_BOX, clip);
        boolean depth = glIsEnabled(GL_DEPTH_TEST), cull = glIsEnabled(GL_CULL_FACE), blend = glIsEnabled(GL_BLEND);
        int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        var shaderColor = RenderSystem.getShaderColor().clone();
        int scene = RenderSystem.getShaderTexture(0);
        try (var samplers = SamplerScope.clear()) {
            if (scissor) RenderSystem.disableScissor();
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, true);
            prepare(source, manual, 0, false, CoronaInspector.bloom);
            destination.bindWrite(true);
            glClearBufferfv(GL_COLOR, 0, CLEAR);
            if (resolveQuad == null) {
                resolveQuad = StarLifterRenderer.uploadMesh(DefaultVertexFormat.POSITION_TEX_COLOR, builder -> {
                    builder.vertex(-1, -1, 0).uv(0, 0).color(-1).endVertex();
                    builder.vertex(1, -1, 0).uv(1, 0).color(-1).endVertex();
                    builder.vertex(1, 1, 0).uv(1, 1).color(-1).endVertex();
                    builder.vertex(-1, 1, 0).uv(0, 1).color(-1).endVertex();
                });
            }
            RenderSystem.setShaderTexture(0, source.getColorTextureId());
            RenderSystem.setShaderColor(1, 1, 1, 1);
            shader.safeGetUniform("ActiveUV").set(1f, 1f);
            configure(shader, source);
            try (var profile = StarLifterProfile.begin("StellarResolve", true)) {
                resolveQuad.bind();
                resolveQuad.drawWithShader(IDENTITY, IDENTITY, shader);
                StarLifterProfile.draw(profile, 1, 4, 0);
                StarLifterProfile.framebuffer(profile);
            } finally {
                VertexBuffer.unbind();
            }
        } finally {
            if (depth) RenderSystem.enableDepthTest();
            if (cull) RenderSystem.enableCull();
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (scissor) RenderSystem.enableScissor(clip[0], clip[1], clip[2], clip[3]);
            RenderSystem.colorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
            RenderSystem.setShaderTexture(0, scene);
            RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    record SamplerScope(int first, int second) implements AutoCloseable {
        static SamplerScope clear() {
            if (!StarLifterPreviewSamples.hasSamplerObjects()) return new SamplerScope(0, 0);
            int first = glGetIntegeri(GL_SAMPLER_BINDING, 0), second = glGetIntegeri(GL_SAMPLER_BINDING, 1);
            if (first != 0) glBindSampler(0, 0);
            if (second != 0) glBindSampler(1, 0);
            return new SamplerScope(first, second);
        }

        @Override
        public void close() {
            if (first != 0) glBindSampler(0, first);
            if (second != 0) glBindSampler(1, second);
        }
    }

    @Override
    public void close() {
        bloom.close();
        bloomBytes = 0;
        highlights = 0;
        if (resolveQuad != null) {
            resolveQuad.close();
            resolveQuad = null;
        }
    }
}
