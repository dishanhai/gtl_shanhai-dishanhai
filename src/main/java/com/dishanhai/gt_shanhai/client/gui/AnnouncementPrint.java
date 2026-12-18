package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AnnouncementPrint {
    private static ShaderInstance shader;

    private AnnouncementPrint() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "announcement_print"),
                    DefaultVertexFormat.POSITION_TEX), ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Announcement illustration unavailable", failure);
        }
    }

    // SHCLIB 0.4.1 reserves 8 px margins, a 104 px shortcut and a 214 px search box.
    // Without the sidebar, the second row can also contain an outline button.
    static Bounds layout(Bounds panel, int titleWidth) {
        if (panel.height() < 100) return null;
        int left = panel.x() + 8 + Math.max(104, titleWidth) + 10;
        int right = panel.right() - 8;
        int room = right - 214 - 10 - left;
        if (panel.width() >= 452 && room >= 144) {
            int height = Math.min(46, room * 5 / 24);
            int width = height * 24 / 5;
            return new Bounds(left + (room - width) / 2, panel.y() + 8 + (48 - height) / 2, width, height);
        }
        return right - left >= 96 ? new Bounds(right - 96, panel.y() + 9, 96, 20) : null;
    }

    static void draw(UiFrame frame, Bounds panel, int titleWidth, boolean reduced) {
        var current = shader;
        if (current == null || frame.preferences().highContrast()) return;
        var area = layout(panel, titleWidth);
        if (area == null) return;
        var gui = frame.graphics();
        gui.flush();
        var previous = RenderSystem.getShader();
        try {
            current.safeGetUniform("Phase").set(reduced ? 0f : Math.floorMod(frame.nowMs(), 4800) / 4800f);
            RenderSystem.setShader(() -> current);
            var matrix = gui.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(matrix, area.x(), area.y(), 0).uv(0, 0).endVertex();
            buffer.vertex(matrix, area.x(), area.bottom(), 0).uv(0, 1).endVertex();
            buffer.vertex(matrix, area.right(), area.bottom(), 0).uv(1, 1).endVertex();
            buffer.vertex(matrix, area.right(), area.y(), 0).uv(1, 0).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> previous);
        }
    }
}
