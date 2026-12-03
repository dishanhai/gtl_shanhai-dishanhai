package com.dishanhai.gt_shanhai.client.renderer;

import com.dishanhai.gt_shanhai.api.DShanhaiStyleRegistry;
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.GuiStateGuard;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.List;

/**
 * The Ring's optional animation layers over UUK's native component renderer.
 */
public class HaloEndTooltipRenderer {

    private static final ResourceLocation TARGET = new ResourceLocation("dishanhai", "halo_end");
    public static boolean shouldRender(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return TARGET.equals(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public static void decorate(GuiGraphics gui, Font font, List<ClientTooltipComponent> rows, int mouseX, int mouseY,
                                com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme theme) {
        if (!ShanhaiUiClientConfig.tooltipAnimation() || UiPreferences.configured().reducedMotion() || theme.cut() < 5) return;
        int width = 0;
        int height = rows.size() > 1 ? 2 : 0;
        for (var row : rows) {
            width = Math.max(width, row.getWidth(font));
            height += row.getHeight();
        }
        var bounds = TooltipPositionResolver.resolve(TooltipSurface.viewport(gui.guiWidth(), gui.guiHeight()),
                new Rect(mouseX, mouseY, 1, 1), Math.max(theme.minimumWidth(), width + 2 * theme.padding()),
                height + 2 * theme.padding(), List.of(), null).bounds();
        int[] colors = DShanhaiStyleRegistry.getRGB("ultimate");
        if (colors.length == 0) return;
        gui.pose().pushPose();
        try {
            gui.pose().translate(0, 0, 400);
            GuiStateGuard.draw(() -> renderAura(gui, bounds.x(), bounds.y(), bounds.right(), bounds.bottom(),
                    System.currentTimeMillis(), colors));
        } finally {
            gui.pose().popPose();
        }
    }

    /** 彩虹旋转光环 — 四角弧线随颜色流动 */
    private static void renderAura(GuiGraphics gui, float x, float y, float x2, float y2,
                                    long time, int[] palette) {
        PoseStack pose = gui.pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float extend = 6f;  // 光环超出边框的距离
        int segments = 20;  // 每角细分
        float cx = (x + x2) / 2f;
        float cy = (y + y2) / 2f;
        float hw = (x2 - x) / 2f + extend;
        float hh = (y2 - y) / 2f + extend;

        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // 四条边上的光点（沿椭圆轨迹旋转）
        float angleStep = 360f / 12;
        for (int i = 0; i < 12; i++) {
            float angle = (float)Math.toRadians(i * angleStep + (time % 6000L) / 6000f * 360);
            float px = cx + (float)Math.cos(angle) * hw;
            float py = cy + (float)Math.sin(angle) * hh;
            float innerX = cx + (float)Math.cos(angle) * (hw - extend);
            float innerY = cy + (float)Math.sin(angle) * (hh - extend);

            int idx = (i + (int)(time / 100) % palette.length) % palette.length;
            int col = palette[idx] | 0x88000000;
            int colFade = palette[idx] | 0x22000000;

            // 每个光点是一小段梯形（从外到内渐变）
            Matrix4f mat = pose.last().pose();
            buf.vertex(mat, px, py, 0).color(col).endVertex();
            buf.vertex(mat, px + 2, py + 2, 0).color(colFade).endVertex();
            buf.vertex(mat, innerX + 2, innerY + 2, 0).color(0x00000000).endVertex();
            buf.vertex(mat, innerX, innerY, 0).color(0x00000000).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.disableBlend();
    }
}
