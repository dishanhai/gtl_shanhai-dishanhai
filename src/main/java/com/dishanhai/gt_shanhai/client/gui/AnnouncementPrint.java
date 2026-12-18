package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicIcon;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.PageTransition;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.io.IOException;
import java.util.List;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AnnouncementPrint {
    private static ShaderInstance shader;
    private static ShaderInstance symbols;
    // Order matches mark() in announcement_icons.fsh.
    private static final List<GraphicIcon> ICONS = List.of(GraphicIcon.SEARCH, GraphicIcon.LINK, GraphicIcon.SUCCESS,
            GraphicIcon.HISTORY, GraphicIcon.TRANSLATE, GraphicIcon.SETTINGS, GraphicIcon.BACK, GraphicIcon.HIDE,
            GraphicIcon.BOOKMARK, GraphicIcon.EXPAND, GraphicIcon.COLLAPSE, GraphicIcon.PREVIOUS, GraphicIcon.NEXT);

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
        symbols = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "announcement_icons"),
                    DefaultVertexFormat.POSITION_TEX), ready -> symbols = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Announcement symbols unavailable", failure);
        }
    }

    // Leave room for the sky without dropping the outline or taking lines from small windows.
    public static Bounds layout(int width, int height) {
        int margin = Math.min(8, Math.min(width, height) / 8);
        int available = width - 2 * margin;
        int column = Math.min(available, Math.clamp(width * 9 / 10, 490, 640));
        int top = Math.max(margin, Math.min(96, height * 23 / 100 - 58));
        return new Bounds((width - column) / 2, top, column, height - top - margin);
    }

    static float phase(long elapsed, boolean reduced) {
        // The release's eight printed frames, held at the last pose while reading.
        return (reduced ? 7L : Math.clamp(elapsed / 100L, 0L, 7L)) / 48f;
    }

    public static void draw(UiScreen screen, GuiGraphics gui, int width, int height, UiPreferences prefs, int skyMode) {
        var current = shader;
        if (current == null || prefs.highContrast() || width <= 0 || height <= 0) {
            gui.fill(0, 0, width, height, prefs.highContrast() ? 0xff000000 : AnnouncementEdition.NIGHT);
            return;
        }
        boolean article = AnnouncementEdition.reader(screen);
        var panel = layout(width, height);
        var area = new Bounds(0, 0, width, height);
        // The theme pass also runs underneath the startup overlay. Start only when the reader is visible.
        long elapsed = Minecraft.getInstance().getOverlay() == null
                ? AnnouncementEdition.elapsed(screen, PageTransition.nowMs()) : 0;
        gui.flush();
        current.safeGetUniform("Phase").set(phase(elapsed, !article || AnnouncementEdition.reduced(prefs)));
        current.safeGetUniform("PrintAspect").set((float) width / height);
        current.safeGetUniform("SpecialEdition").set(AnnouncementEdition.specialSky(screen) ? 1f : 0f);
        current.safeGetUniform("ReadingMode").set((float) skyMode);
        current.safeGetUniform("Compact").set(AnnouncementLayout.of(panel).rail() == 0 ? 1f : 0f);
        current.safeGetUniform("Horizon").set((panel.y() + 58f + 2 * screen.viewport().y()) / height);
        quad(gui, area, current);
    }

    static float progress(long elapsed, boolean reduced) {
        return reduced ? 1f : Math.clamp(elapsed / 75L, 0L, 7L) / 7f;
    }

    public static boolean drawIcon(UiScreen page, GraphicIcon icon, GuiGraphics gui, int x, int y, int scale,
                                   int argb, UiPreferences prefs) {
        int id = ICONS.indexOf(icon);
        if (id < 0 || symbols == null) return false;
        if ((argb >>> 24) == 0 || scale <= 0) return true;
        int size = GraphicIcon.size(scale);
        int inset = prefs.highContrast() ? 0 : size / 10;
        return drawMark(page, id, gui, x + inset, y + inset, size - 2 * inset, argb, prefs);
    }

    public static boolean stamp(UiScreen page, GuiGraphics gui, int x, int y, int size, UiPreferences prefs) {
        return symbols != null && drawMark(page, ICONS.size(), gui, x, y, size, 0xffef966c, prefs);
    }

    private static boolean drawMark(UiScreen page, int id, GuiGraphics gui, int x, int y, int size,
                                    int argb, UiPreferences prefs) {
        long elapsed = Minecraft.getInstance().getOverlay() == null
                ? AnnouncementEdition.elapsed(page, PageTransition.nowMs()) : 0;
        gui.flush();
        var tint = RenderSystem.getShaderColor();
        symbols.safeGetUniform("Icon").set((float) id);
        symbols.safeGetUniform("Progress").set(progress(elapsed, AnnouncementEdition.reduced(prefs)));
        symbols.safeGetUniform("Ink").set(tint[0] * (argb >> 16 & 255) / 255f, tint[1] * (argb >> 8 & 255) / 255f,
                tint[2] * (argb & 255) / 255f, tint[3] * (argb >>> 24) / 255f);
        boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            quad(gui, new Bounds(x, y, size, size), symbols);
        } finally {
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (!blending) RenderSystem.disableBlend();
        }
        return true;
    }

    private static void quad(GuiGraphics gui, Bounds area, ShaderInstance current) {
        var previous = RenderSystem.getShader();
        try {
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
