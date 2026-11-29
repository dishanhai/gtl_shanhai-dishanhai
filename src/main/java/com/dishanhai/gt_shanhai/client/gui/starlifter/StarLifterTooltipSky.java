package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;

final class StarLifterTooltipSky {
    private static ShaderInstance shader;

    private StarLifterTooltipSky() {}

    static void register(RegisterShadersEvent event) throws IOException {
        shader = null;
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("gt_shanhai", "star_lifter_tooltip"), DefaultVertexFormat.POSITION_TEX),
                loaded -> shader = loaded);
    }

    static boolean draw(GuiGraphics gui, float width, float height, float alpha, float time,
                        float dx, float dy, int accent, int quality, boolean preview, boolean contrast) {
        if (shader == null) return false;
        var previous = RenderSystem.getShader();
        var matrix = gui.pose().last().pose();
        var buffer = Tesselator.getInstance().getBuilder();
        shader.safeGetUniform("Viewport").set(width, height, dx, dy);
        shader.safeGetUniform("Scene").set(time, alpha, (float) quality, preview ? 1f : 0f);
        shader.safeGetUniform("Accent").set((accent >> 16 & 255) / 255f, (accent >> 8 & 255) / 255f,
                (accent & 255) / 255f, contrast ? .45f : 1f);
        RenderSystem.setShader(() -> shader);
        try {
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, 0, 0, 0).uv(0, 0).endVertex();
            buffer.vertex(matrix, 0, height, 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, width, height, 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, width, 0, 0).uv(1, 0).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
        return true;
    }
}
