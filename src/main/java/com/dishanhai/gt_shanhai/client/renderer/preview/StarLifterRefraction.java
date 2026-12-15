package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT16;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT24;
import static org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT32;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;

/** A bounded color/depth snapshot of the current world target, shared by visible installations. */
public final class StarLifterRefraction {
    private static final int MAX_SIDE = 1024;
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Vector4f PROJECTED = new Vector4f();
    private static final Matrix4f VIEW = new Matrix4f(), NODE_FRAME = new Matrix4f();
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final String[] NODE_UNIFORMS = {"Node0", "Node1", "Node2", "Node3"};
    private static final int[] COLOR_MASK = new int[4];
    private static ShaderInstance shader;
    private static VertexBuffer quad;
    private static int framebuffer, color, depth, width, height, sourceDepth = -1, depthFormat;
    private static boolean complete, sourceStencil;

    private StarLifterRefraction() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_refraction"),
                    DefaultVertexFormat.POSITION), loaded -> shader = loaded);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Star Lifter refraction shader unavailable", failure);
        }
    }

    static boolean draw(RenderTarget target, Matrix4f pose, Matrix4f projection, Quaternionf heading,
                        StarLifterEffects.Activity activity, float strength) {
        if (shader == null || strength <= .01f || target.getDepthTextureId() <= 0
                || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != target.frameBufferId
                || glGetInteger(GL_SAMPLES) > 1 || glIsEnabled(GL_SCISSOR_TEST)) return false;
        int w = target.viewWidth, h = target.viewHeight;
        VIEW.set(RenderSystem.getModelViewMatrix()).mul(pose);
        float distance = -VIEW.m32();
        float scale = (float) Math.sqrt(VIEW.m10() * VIEW.m10() + VIEW.m11() * VIEW.m11() + VIEW.m12() * VIEW.m12());
        float fieldRadius = .63f * scale;
        if (distance <= fieldRadius * 2.1f) return false;
        projection.transform(PROJECTED.set(VIEW.m30(), VIEW.m31(), -distance, 1));
        float x = (.5f + .5f * PROJECTED.x / PROJECTED.w) * w;
        float y = (.5f + .5f * PROJECTED.y / PROJECTED.w) * h;
        float radius = h * .5f * Math.abs(projection.m11()) * fieldRadius / distance;
        float extent = radius + 7;
        int left = Math.max(0, (int) Math.floor(x - extent)), right = Math.min(w, (int) Math.ceil(x + extent));
        int bottom = Math.max(0, (int) Math.floor(y - extent)), top = Math.min(h, (int) Math.ceil(y + extent));
        int copyWidth = right - left, copyHeight = top - bottom;
        if (radius < 12 || copyWidth < 4 || copyHeight < 4 || copyWidth > MAX_SIDE || copyHeight > MAX_SIDE) return false;
        // Close views can cover most of the screen. The independent containment glow remains visible there.
        if (copyWidth * copyHeight > w * (long) h * .16) return false;
        // Keep the full depth span of the rig and the fixed control bay out of the source image.
        projection.transform(PROJECTED.set(0, 0, -distance - scale * 1.45f, 1));
        float behindRig = .5f + .5f * PROJECTED.z / PROJECTED.w;

        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean depthTest = glIsEnabled(GL_DEPTH_TEST), depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        boolean blend = glIsEnabled(GL_BLEND);
        glGetIntegerv(GL_COLOR_WRITEMASK, COLOR_MASK);
        RenderSystem.activeTexture(GL_TEXTURE0);
        int previousColor = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0 + 1);
        int previousDepth = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0);
        try (var profile = StarLifterProfile.begin("Refraction", true)) {
            if (capture(target, left, bottom, right, top) == 0) return false;
            StarLifterProfile.framebuffer(profile);
            shader.setSampler("SceneColor", color);
            shader.setSampler("SceneDepth", depth);
            shader.safeGetUniform("ClipRect").set(2f * left / w - 1, 2f * bottom / h - 1,
                    2f * right / w - 1, 2f * top / h - 1);
            shader.safeGetUniform("CopyRect").set((float) left, (float) bottom, (float) copyWidth, (float) copyHeight);
            shader.safeGetUniform("TextureSize").set((float) width, (float) height);
            shader.safeGetUniform("Lens").set(x, y, radius, behindRig);
            shader.safeGetUniform("Field").set(strength, activity.wave(), activity.waveNode() < 0 ? 0 : 1,
                    StarLifterGeometry.photosphereScale(activity.reserveFraction()));
            NODE_FRAME.set(VIEW).rotate(heading)
                    .rotate(StarLifterGeometry.RINGS.getFirst().orientation(activity.ringTicks(), ROTATION));
            float root = (float) StarLifterGeometry.collectorFaceRadius();
            for (int i = 0; i < NODE_UNIFORMS.length; i++) {
                int bay = i == 3 ? activity.waveNode() : i * 4;
                if (i == 3 && bay >= 0) NODE_FRAME.set(VIEW).rotate(heading)
                        .rotate(StarLifterGeometry.RINGS.getFirst().orientation(activity.wavePhase(), ROTATION));
                double angle = StarLifterGeometry.collectorFaceAngle(Math.max(0, bay));
                PROJECTED.set((float) Math.cos(angle) * root, 0, (float) Math.sin(angle) * root, 1);
                projection.transform(NODE_FRAME.transform(PROJECTED));
                float px = (.5f + .5f * PROJECTED.x / PROJECTED.w) * w;
                float py = (.5f + .5f * PROJECTED.y / PROJECTED.w) * h;
                float weight = bay < 0 || PROJECTED.w <= 0 || (activity.nodeFaults() & 1 << bay) != 0 && i != 3 ? 0 : 1;
                shader.safeGetUniform(NODE_UNIFORMS[i]).set((px - x) / radius, (py - y) / radius, weight);
            }
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            glColorMask(true, true, true, false);
            drawQuad(shader);
            StarLifterProfile.draw(profile, 1, 4, 0);
            return true;
        } finally {
            VertexBuffer.unbind();
            glColorMask(COLOR_MASK[0] != 0, COLOR_MASK[1] != 0, COLOR_MASK[2] != 0, COLOR_MASK[3] != 0);
            RenderSystem.depthMask(depthWrite);
            if (depthTest) RenderSystem.enableDepthTest();
            if (blend) RenderSystem.enableBlend();
            RenderSystem.activeTexture(GL_TEXTURE0 + 1);
            RenderSystem.bindTexture(previousDepth);
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(previousColor);
            RenderSystem.activeTexture(unit);
        }
    }

    static void drawQuad(ShaderInstance consumer) {
        if (quad == null) quad = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION, builder -> {
            builder.vertex(0, 0, 0).endVertex();
            builder.vertex(1, 0, 0).endVertex();
            builder.vertex(1, 1, 0).endVertex();
            builder.vertex(0, 1, 0).endVertex();
        });
        quad.bind();
        quad.drawWithShader(IDENTITY, IDENTITY, consumer);
    }

    static int capture(RenderTarget target, int left, int bottom, int right, int top) {
        return capture(target, left, bottom, right, top, right - left, top - bottom);
    }

    /** Copies the current world color and depth into a shared, bounded pair of textures. */
    public static boolean sampleRegion(RenderTarget target, int left, int bottom, int right, int top,
                                       ShaderInstance consumer) {
        return sampleRegion(target, left, bottom, right, top, consumer, true, MAX_SIDE);
    }

    /** Copies each pixel when the consumer uses the snapshot to preserve or replace scene depth. */
    public static boolean sampleNativeRegion(RenderTarget target, int left, int bottom, int right, int top,
                                             ShaderInstance consumer, ShaderInstance... additional) {
        return sampleRegion(target, left, bottom, right, top, consumer, true, Integer.MAX_VALUE, additional);
    }

    /** Retains single-pixel depth discontinuities without reading the shader pack's final color. */
    public static boolean sampleNativeDepthRegion(RenderTarget target, int left, int bottom, int right, int top,
                                                  ShaderInstance consumer, ShaderInstance... additional) {
        return sampleRegion(target, left, bottom, right, top, consumer, false, Integer.MAX_VALUE, additional);
    }

    public static boolean sampleDepthRegion(RenderTarget target, int left, int bottom, int right, int top,
                                            ShaderInstance consumer) {
        return sampleRegion(target, left, bottom, right, top, consumer, false, MAX_SIDE);
    }

    public static boolean sampleDepthRegion(RenderTarget target, int left, int bottom, int right, int top,
                                            ShaderInstance consumer, ShaderInstance... additional) {
        return sampleRegion(target, left, bottom, right, top, consumer, false, MAX_SIDE, additional);
    }

    private static boolean sampleRegion(RenderTarget target, int left, int bottom, int right, int top,
                                        ShaderInstance consumer, boolean copyColor, int maxSide,
                                        ShaderInstance... additional) {
        if (target.getDepthTextureId() <= 0 || target.frameBufferId != glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)
                || glGetInteger(GL_SAMPLES) > 1 || glIsEnabled(GL_SCISSOR_TEST)) return false;
        int regionWidth = right - left, regionHeight = top - bottom;
        if (regionWidth < 2 || regionHeight < 2) return false;
        float scale = Math.min(1f, maxSide / (float) Math.max(regionWidth, regionHeight));
        int textureWidth = Math.max(1, Math.round(regionWidth * scale));
        int textureHeight = Math.max(1, Math.round(regionHeight * scale));
        if (capture(target, left, bottom, right, top, textureWidth, textureHeight, copyColor) == 0) return false;
        if (copyColor) consumer.setSampler("SceneColor", color);
        bindDepth(consumer, left, bottom, regionWidth, regionHeight, textureWidth, textureHeight);
        for (ShaderInstance shader : additional) {
            if (shader != null) bindDepth(shader, left, bottom, regionWidth, regionHeight, textureWidth, textureHeight);
        }
        return true;
    }

    private static void bindDepth(ShaderInstance consumer, int left, int bottom, int regionWidth, int regionHeight,
                                  int textureWidth, int textureHeight) {
        consumer.setSampler("SceneDepth", depth);
        consumer.safeGetUniform("CopyRect").set((float) left, (float) bottom, (float) regionWidth, (float) regionHeight);
        consumer.safeGetUniform("CopyUv").set(textureWidth / (float) width, textureHeight / (float) height);
    }

    private static int capture(RenderTarget target, int left, int bottom, int right, int top,
                               int copyWidth, int copyHeight) {
        return capture(target, left, bottom, right, top, copyWidth, copyHeight, true);
    }

    private static int capture(RenderTarget target, int left, int bottom, int right, int top,
                               int copyWidth, int copyHeight, boolean copyColor) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            int source = target.getDepthTextureId();
            // Forge can rebuild depth in-place when enabling stencil. A reused GL name does
            // not guarantee a matching internal format, which is required by glBlitFramebuffer.
            boolean stencil = target.isStencilEnabled();
            if (sourceDepth != source || sourceStencil != stencil || width < copyWidth || height < copyHeight) {
                int texture = glGetInteger(GL_TEXTURE_BINDING_2D);
                int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
                try {
                    if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
                    resize(source, target.getColorTextureId(), copyWidth, copyHeight);
                    sourceStencil = stencil;
                } finally {
                    RenderSystem.bindTexture(texture);
                    if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
                }
            }
            if (!complete) return 0;
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glBlitFramebuffer(left, bottom, right, top, 0, 0, copyWidth, copyHeight,
                    (copyColor ? GL_COLOR_BUFFER_BIT : 0) | GL_DEPTH_BUFFER_BIT, GL_NEAREST);
            return framebuffer;
        } finally {
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        }
    }

    private static void resize(int source, int sourceColor, int copyWidth, int copyHeight) {
        sourceDepth = source;
        width = Math.max(width, (copyWidth + 127) / 128 * 128);
        height = Math.max(height, (copyHeight + 127) / 128 * 128);
        RenderSystem.bindTexture(sourceColor);
        int colorFormat = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
        if (colorFormat != GL_RGBA8 && colorFormat != GL_RGBA) {
            complete = false;
            return;
        }
        RenderSystem.bindTexture(sourceDepth);
        depthFormat = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT);
        if (depthFormat == GL_DEPTH_COMPONENT) {
            int bits = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_DEPTH_SIZE);
            depthFormat = bits <= 16 ? GL_DEPTH_COMPONENT16 : bits <= 24 ? GL_DEPTH_COMPONENT24 : GL_DEPTH_COMPONENT32;
        }
        boolean stencil = depthFormat == GL_DEPTH24_STENCIL8 || depthFormat == GL_DEPTH32F_STENCIL8;
        if (!stencil && depthFormat != GL_DEPTH_COMPONENT16 && depthFormat != GL_DEPTH_COMPONENT24
                && depthFormat != GL_DEPTH_COMPONENT32 && depthFormat != GL_DEPTH_COMPONENT32F) {
            complete = false;
            return;
        }
        if (color == 0) {
            framebuffer = glGenFramebuffers();
            color = GlStateManager._genTexture();
            depth = GlStateManager._genTexture();
        }
        int depthType = depthFormat == GL_DEPTH24_STENCIL8 ? GL_UNSIGNED_INT_24_8
                : depthFormat == GL_DEPTH32F_STENCIL8 ? GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL_FLOAT;
        allocate(color, GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE, GL_LINEAR);
        allocate(depth, depthFormat, stencil ? GL_DEPTH_STENCIL : GL_DEPTH_COMPONENT, depthType, GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_TEXTURE_2D, 0, 0);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT,
                GL_TEXTURE_2D, depth, 0);
        complete = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
    }

    private static void allocate(int texture, int internal, int format, int type, int filter) {
        RenderSystem.bindTexture(texture);
        glTexImage2D(GL_TEXTURE_2D, 0, internal, width, height, 0, format, type, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    static void release() {
        if (quad != null) {
            quad.close();
            quad = null;
        }
        if (color != 0) {
            glDeleteFramebuffers(framebuffer);
            GlStateManager._deleteTexture(color);
            GlStateManager._deleteTexture(depth);
            framebuffer = color = depth = width = height = 0;
        }
        sourceDepth = -1;
        complete = false;
    }
}
