package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarEngineeringArt;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/** Two independent, texture-free passes. No Jade types in the shader reload path. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MillenniumJadeArt {
    static final int GOLD = 0xffefce91;
    static final int IVORY = 0xfffff3da;
    private static final int PERIOD = 4800;
    private static ShaderInstance ink;
    private static ShaderInstance sky;

    private MillenniumJadeArt() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        ink = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_jade"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> ink = loaded);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Millennium Jade ink unavailable, keeping the native block icon", failure);
        }
        sky = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_jade_sky"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> sky = loaded);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Millennium Jade sky unavailable, keeping the plain panel", failure);
        }
    }

    static boolean available() { return ink != null; }

    static void draw(GuiGraphics graphics, int motif, float x, float y, boolean motion, float alpha) {
        if (ink == null || alpha <= 0) return;
        ink.safeGetUniform("Plate").set((float) motif, phase(motion, PERIOD), alpha, motion ? 1f : 0f);
        quad(graphics, ink, x - 24, y - 20, x + 24, y + 20);
    }

    static void sky(GuiGraphics graphics, int width, int height, int motif, boolean motion, float strength) {
        if (sky == null || strength <= 0 || width <= 4 || height <= 4) return;
        sky.safeGetUniform("Sky").set((float) width, (float) height, phase(motion, PERIOD * 3), strength);
        sky.safeGetUniform("Motif").set((float) motif);
        quad(graphics, sky, 1, 1, width - 1, height - 1);
    }

    private static float phase(boolean motion, int period) {
        return motion ? (Util.getMillis() % period) / (float) period : 0;
    }

    private static void quad(GuiGraphics graphics, ShaderInstance shader, float x, float y, float right, float bottom) {
        graphics.flush();
        var previous = RenderSystem.getShader();
        var matrix = graphics.pose().last().pose();
        var buffer = Tesselator.getInstance().getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.setShader(() -> shader);
        try {
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, x, y, 0).uv(0, 0).endVertex();
            buffer.vertex(matrix, x, bottom, 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, right, bottom, 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, right, y, 0).uv(1, 0).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
    }

    /** The scale always spans a single measured batch, regardless of its duration. */
    static void scale(StellarEngineeringArt pen, float start, float end, float y, float progress, int muted) {
        float marker = start + (end - start) * progress;
        int ticks = end - start < 100 ? 20 : 40;
        for (int i = 0; i <= ticks; i++) {
            float x = start + (end - start) * i / ticks;
            float half = i % 5 == 0 ? 3.2f : 1.55f;
            pen.line(x, y - half, x, y + half, x < marker ? GOLD : muted, .74f);
        }
        pen.line(start, y, marker, y, GOLD, .8f);
        pen.diamond(marker, y, 2.35f, GOLD);
        pen.diamond(marker, y, .9f, IVORY);
    }
}
