package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.machine.OrbitMeshState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput.*;
import static org.lwjgl.opengl.GL20C.*;

/** The projected target and its two-segment callout share a single antialiased overlay. */
final class HelioliftLeader {
    private static ShaderInstance shader;

    private HelioliftLeader() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        HelioliftArt.register(event, "heliolift_leader", DefaultVertexFormat.POSITION_COLOR_TEX, candidate -> {
            int id = candidate.getId();
            if (acceptsDraw(candidate) && glGetAttribLocation(id, "Position") == 0
                    && glGetAttribLocation(id, "Color") == 1 && glGetAttribLocation(id, "UV0") == 2
                    && VEC4.required(candidate, "Route") && VEC2.required(candidate, "Marker")) {
                shader = candidate;
            } else {
                GTDishanhaiMod.LOGGER.warn("Incompatible Heliolift leader shader, using GUI markers");
            }
        });
    }

    static boolean draw(GuiGraphics g, int x, int y, int elbowX, int endY, int endX,
                        int radius, int color, boolean back, boolean fault) {
        if (shader == null || radius <= 0) return false;
        if ((color >>> 24) == 0) return true;
        g.flush();
        try (var ignored = new OrbitMeshState()) {
            RenderSystem.setShader(() -> shader);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            float bend = (float) elbowX - x, rise = (float) endY - y, end = (float) endX - x;
            shader.safeGetUniform("Route").set(bend, rise, end, (float) radius);
            shader.safeGetUniform("Marker").set(back ? 1f : 0f, fault ? 1f : 0f);
            var out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            emit(out, g.pose().last().pose(), x, y, bend, rise, end, radius, color);
            BufferUploader.drawWithShader(out.end());
            return true;
        } finally {
            BufferUploader.invalidate();
        }
    }

    // Only cover the annotation's bounds. The GUI's existing viewport scissor still applies.
    static void emit(VertexConsumer out, Matrix4f pose, int x, int y, float bend, float rise, float end,
                     float radius, int color) {
        float pad = 3 + radius * .18f;
        float left = Math.min(-radius, Math.min(bend, end)) - pad;
        float right = Math.max(radius, Math.max(bend, end)) + pad;
        float top = Math.min(-radius, rise) - pad;
        float bottom = Math.max(radius, rise) + pad;
        out.vertex(pose, x + left, y + top, 0).color(color).uv(left, top).endVertex();
        out.vertex(pose, x + left, y + bottom, 0).color(color).uv(left, bottom).endVertex();
        out.vertex(pose, x + right, y + bottom, 0).color(color).uv(right, bottom).endVertex();
        out.vertex(pose, x + right, y + top, 0).color(color).uv(right, top).endVertex();
    }
}
