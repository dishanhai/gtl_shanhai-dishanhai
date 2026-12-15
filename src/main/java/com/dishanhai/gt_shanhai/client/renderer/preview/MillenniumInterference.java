package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL33.*;

/** 只在每颗掩体的屏幕投影附近折射。泛光合成完成后才读取主目标，绝不采样正在写入的附件。 */
final class MillenniumInterference {
    private static ShaderInstance shader;
    private static final List<Lens> pending = new ArrayList<>();
    private static final int[] mask = new int[4], viewport = new int[4];

    private MillenniumInterference() {}

    static void register(RegisterShadersEvent event) {
        release();
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_interference"),
                    DefaultVertexFormat.POSITION), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium refraction unavailable, retaining shield geometry", error);
        }
    }

    static void release() {
        shader = null;
        clear();
    }

    static void clear() {
        pending.clear();
    }

    record Lens(int left, int bottom, int right, int top, float x, float y, float radius, float front,
                float dx, float dy, float phase) {}

    static Lens project(Matrix4f view, Matrix4f projection, Matrix4f orbit, int side, double tick, int w, int h) {
        var p = view.transform(new Vector4f(side * orbit.m30(), side * orbit.m31(), side * orbit.m32(), 1));
        float distance = -p.z;
        if (distance <= 2 * MillenniumShelter.RADIUS || w < 2 || h < 2) return null;
        var clip = projection.transform(new Vector4f(p));
        if (clip.w <= 0 || Math.abs(clip.z) >= clip.w) return null;
        float radius = .5f * h * Math.abs(projection.m11()) * MillenniumShelter.RADIUS / clip.w;
        if (!(radius > 2 && radius < 180)) return null;
        float x = (.5f + .5f * clip.x / clip.w) * w, y = (.5f + .5f * clip.y / clip.w) * h;
        float extent = 2.75f * radius + 2;
        int left = Math.max(0, (int) Math.floor(x - extent)), right = Math.min(w, (int) Math.ceil(x + extent));
        int bottom = Math.max(0, (int) Math.floor(y - extent)), top = Math.min(h, (int) Math.ceil(y + extent));
        if (right - left < 4 || top - bottom < 4) return null;
        // Differentiate x/w and y/w. The apparent velocity also changes with distance.
        var tangent = view.transform(new Vector4f(-side * orbit.m20(), -side * orbit.m21(), -side * orbit.m22(), 0));
        projection.transform(tangent);
        float dx = w * (tangent.x - clip.x / clip.w * tangent.w);
        float dy = h * (tangent.y - clip.y / clip.w * tangent.w);
        float length = Math.max(.001f, (float) Math.hypot(dx, dy));
        p.z += MillenniumShelter.RADIUS;
        projection.transform(p);
        float front = .5f + .5f * p.z / p.w;
        float phase = (float) ((tick % 60) / 60 + (side < 0 ? .5 : 0) + .065);
        return new Lens(left, bottom, right, top, x, y, radius, front, dx / length, dy / length, phase);
    }

    static void submit(RenderTarget target, Matrix4f view, Matrix4f projection, Matrix4f orbit, double tick,
                       boolean deferred) {
        if (shader == null) return;
        for (int side = 1; side >= -1; side -= 2) {
            var lens = project(view, projection, orbit, side, tick, target.viewWidth, target.viewHeight);
            if (lens == null) continue;
            if (deferred) pending.add(lens);
            else draw(target, lens);
        }
    }

    static void resolve(RenderTarget target) {
        for (var lens : pending) draw(target, lens);
    }

    private static void draw(RenderTarget target, Lens lens) {
        if (target.frameBufferId <= 0 || target.width != target.viewWidth || target.height != target.viewHeight
                || glIsEnabled(GL_FRAMEBUFFER_SRGB) || glIsEnabled(GL_STENCIL_TEST)) return;
        glGetIntegerv(GL_VIEWPORT, viewport);
        if (viewport[0] != 0 || viewport[1] != 0 || viewport[2] != target.width || viewport[3] != target.height) return;
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean depthTest = glIsEnabled(GL_DEPTH_TEST), depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        boolean blend = glIsEnabled(GL_BLEND);
        glGetIntegerv(GL_COLOR_WRITEMASK, mask);
        int sampler0 = glGetIntegeri(GL_SAMPLER_BINDING, 0), sampler1 = glGetIntegeri(GL_SAMPLER_BINDING, 1);
        RenderSystem.activeTexture(GL_TEXTURE1);
        int depth = glGetInteger(GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(GL_TEXTURE0);
        int color = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            if (!StarLifterRefraction.sampleRegion(target, lens.left, lens.bottom, lens.right, lens.top, shader)) return;
            shader.safeGetUniform("ClipRect").set(2f * lens.left / target.width - 1, 2f * lens.bottom / target.height - 1,
                    2f * lens.right / target.width - 1, 2f * lens.top / target.height - 1);
            shader.safeGetUniform("Lens").set(lens.x, lens.y, lens.radius, lens.front);
            shader.safeGetUniform("Motion").set(lens.dx, lens.dy, lens.phase);
            glBindSampler(0, 0);
            glBindSampler(1, 0);
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            glColorMask(true, true, true, false);
            StarLifterRefraction.drawQuad(shader);
        } finally {
            VertexBuffer.unbind();
            glColorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
            RenderSystem.depthMask(depthWrite);
            if (depthTest) RenderSystem.enableDepthTest();
            if (blend) RenderSystem.enableBlend();
            glBindSampler(0, sampler0);
            glBindSampler(1, sampler1);
            RenderSystem.activeTexture(GL_TEXTURE1);
            RenderSystem.bindTexture(depth);
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(color);
            RenderSystem.activeTexture(active);
        }
    }
}
