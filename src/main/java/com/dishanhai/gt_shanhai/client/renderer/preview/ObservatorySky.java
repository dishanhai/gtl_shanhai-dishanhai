// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ObservatorySky {
    private static ShaderInstance shader;

    private ObservatorySky() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        AstralScene.reload(event.getResourceProvider());
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "observatory"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> shader = loaded);
        } catch (IOException exception) {
            GTDishanhaiMod.LOGGER.warn("Could not load the observatory shader", exception);
        }
    }

    public static boolean draw(GuiGraphics graphics, int width, int height, float time,
                               float x, float y, float archive, float ceremony, float open, int detail) {
        return draw(graphics, width, height, time, x, y, archive, ceremony, open, detail, false);
    }

    public static boolean draw(GuiGraphics graphics, int width, int height, float time,
                               float x, float y, float archive, float ceremony, float open, int detail,
                               boolean terminal) {
        return draw(graphics, width, height, time, x, y, archive, ceremony, open, detail, terminal, null);
    }

    public static boolean draw(GuiGraphics graphics, int width, int height, float time,
                               float x, float y, float archive, float ceremony, float open, int detail,
                               boolean terminal, AstralScene scene) {
        var current = shader;
        if (current == null) return false;
        tint(current, scene == null ? 0 : scene.light(), 0f);
        current.safeGetUniform("Scene").set(width / (float) height, time, open, (float) detail);
        current.safeGetUniform("Camera").set(x, y, archive, ceremony);
        current.safeGetUniform("Terminal").set(terminal ? 1f : 0f);
        quad(graphics, current, 0, 0, width, height);
        return true;
    }

    /** Draws an opaque sky from background layers only. The caller adds models, materials and text afterwards. */
    public static void drawAstral(GuiGraphics graphics, int left, int top, int width, int height,
                                  AstralScene scene, int detail, float time, float x, float y, float quiet) {
        if (width <= 0 || height <= 0) return;
        var current = shader;
        if (current == null || detail < 0) {
            graphics.fill(left, top, left + width, top + height, AstralPalette.DEEP_SPACE);
            return;
        }
        var profile = scene.profile();
        tint(current, scene.light(), 1f);
        current.safeGetUniform("AstralField").set(profile.seed(), profile.axis(), profile.latitude(), profile.curvature());
        current.safeGetUniform("Scene").set(width / (float) height, time, profile.light(), (float) detail);
        current.safeGetUniform("Camera").set(x, y, quiet, profile.stars());
        try (var sample = StarLifterProfile.begin("Astral.Sky", true)) {
            quad(graphics, current, left, top, width, height);
            StarLifterProfile.draw(sample, 1, 4, 0);
        }
    }

    private static void tint(ShaderInstance current, int color, float skyMode) {
        current.safeGetUniform("AstralTint").set((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f,
                (color & 255) / 255f, skyMode);
    }

    private static void quad(GuiGraphics graphics, ShaderInstance current, int left, int top, int width, int height) {
        graphics.flush();
        var previous = RenderSystem.getShader();
        try {
            RenderSystem.setShader(() -> current);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, left, top + height, 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, left + width, top + height, 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, left + width, top, 0).uv(1, 0).endVertex();
            buffer.vertex(matrix, left, top, 0).uv(0, 0).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
    }
}
