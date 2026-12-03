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
        var current = shader;
        if (current == null) return false;
        graphics.flush();
        var previous = RenderSystem.getShader();
        try {
            current.safeGetUniform("Scene").set(width / (float) height, time, open, (float) detail);
            current.safeGetUniform("Camera").set(x, y, archive, ceremony);
            RenderSystem.setShader(() -> current);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, 0, height, 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, width, height, 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, width, 0, 0).uv(1, 0).endVertex();
            buffer.vertex(matrix, 0, 0, 0).uv(0, 0).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
        return true;
    }
}
