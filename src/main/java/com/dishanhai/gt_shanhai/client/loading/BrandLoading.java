package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiSkeletonMotion;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

/** Shared rendering for real waiting states. Bounds and progress belong to the caller. */
@Mod.EventBusSubscriber(modid = "gt_shanhai", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BrandLoading {
    public enum Style { ORBITAL, MEGASTRUCTURE, DATA_SCAN, STELLAR_RESONANCE, SKELETON, TERMINAL_LINK, INLINE }
    public enum Theme {
        GROUP(0x65aff5), ENGINEERING(0x60dfdb), STELLAR(0xf1be75);
        final int color;
        Theme(int color) { this.color = color; }
    }

    public static final float UNKNOWN = -1f;
    public static final int STARLIGHT = 0xdce6ef, SPACE = 0x060c17;
    private static final String SHADER_STAGE = "brand.loading.shader.initialize";
    private static final String FIRST_DRAW = "brand.loading.resource.first_submission";
    private static final String SCENE = "brand.loading.shader.scene";
    private static ShaderInstance shader;
    private static boolean firstDraw;

    private BrandLoading() {}

    public enum TooltipWait implements TooltipComponent, ClientTooltipComponent {
        ENGINEERING;

        @Override public int getHeight() { return 3; }
        @Override public int getWidth(Font font) { return 34; }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            draw(graphics, Style.INLINE, Theme.ENGINEERING, x, y, 34, 2, UNKNOWN, 1, false);
        }
    }

    @SubscribeEvent
    public static void registerTooltip(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(TooltipWait.class, component -> component);
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        long started = System.nanoTime();
        boolean failed = true;
        try (var ignored = StarLifterProfile.begin(SHADER_STAGE, false)) {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation("gt_shanhai", "brand_loading"), DefaultVertexFormat.POSITION_TEX), loaded -> {
                shader = loaded;
                firstDraw = true;
            });
            failed = false;
        } catch (IOException | RuntimeException failure) {
            LogManager.getLogger("gt_shanhai:loading").warn("Brand loading shader unavailable", failure);
        } finally {
            ShanhaiLoadingProfiler.brandMilestone(SHADER_STAGE, started, failed);
        }
    }

    public static long now() { return ShBetterUiApi.motion().nowMs(); }
    public static boolean reducedMotion() {
        return ShanhaiLoadingPreferences.reduceMotion() || ShanhaiLoadingPreferences.brandQuality() == BrandMotion.Quality.REDUCED;
    }

    public static void draw(GuiGraphics g, Style style, Theme theme, int x, int y, int width, int height,
                            float fraction, float opacity, boolean reduced) {
        draw(g, style, theme, x, y, width, height, fraction, opacity, reduced, now());
    }

    public static void draw(GuiGraphics g, Style style, Theme theme, int x, int y, int width, int height,
                            float fraction, float opacity, boolean reduced, long now) {
        if (width <= 0 || height <= 0 || opacity <= .01f) return;
        var quality = ShanhaiLoadingPreferences.brandQuality();
        reduced |= reducedMotion();
        long time = reduced ? 0 : now;
        if (style == Style.SKELETON) {
            skeleton(g, theme, x, y, width, height, opacity, reduced, time);
        } else if (height <= 3 || style == Style.INLINE || shader == null) {
            bar(g, theme, x, y + (height - Math.min(height, 2)) / 2, width, Math.min(height, 2),
                    fraction, opacity, reduced, time);
        } else {
            scene(g, style, theme, x, y, width, height, fraction, opacity, 1, 0, quality, time);
        }
    }

    /** Call with the target screen's actual placeholder rows or cards. */
    public static void skeleton(GuiGraphics g, Theme theme, int x, int y, int width, int height,
                                float opacity, boolean reduced, long now) {
        if (width <= 0 || height <= 0 || opacity <= .01f) return;
        var bounds = new Bounds(x, y, width, height);
        g.fill(x, y, x + width, y + height, UiSkeletonMotion.fill(
                new Bounds(0, 0, g.guiWidth(), g.guiHeight()), bounds, now,
                reduced || reducedMotion(),
                0x341e3044, 0x58000000 | theme.color, opacity));
    }

    static void bar(GuiGraphics g, Theme theme, int x, int y, int width, int height,
                    float fraction, float opacity, boolean reduced, long now) {
        if (width <= 0 || height <= 0) return;
        g.fill(x, y, x + width, y + height, ink(theme.color, .18f * opacity));
        if (fraction >= 0) {
            int edge = x + Math.round(width * Math.min(1, fraction));
            if (edge > x) g.fill(x, y, edge, y + height, ink(theme.color, opacity));
        } else {
            int span = Math.max(1, width / 4);
            float phase = Math.floorMod(now, 1600) / 800f;
            float travel = reduced ? .5f : BrandMotion.ramp(1 - Math.abs(phase - 1), 0, 1);
            int left = x + Math.round((width - span) * travel);
            g.fill(left, y, left + span, y + height, ink(theme.color, opacity));
        }
    }

    static boolean scene(GuiGraphics g, Style style, Theme theme, int x, int y, int w, int h,
                         float fraction, float opacity, float reveal, float exit, BrandMotion.Quality quality, long now) {
        ShaderInstance current = shader;
        if (current == null || opacity <= .01f) return false;
        boolean initial = firstDraw;
        firstDraw = false;
        long started = initial ? System.nanoTime() : 0;
        try (var ignored = StarLifterProfile.begin(initial ? FIRST_DRAW : SCENE, true)) {
            StarLifterProfile.draw(ignored, 1, 4, 80);
            g.flush();
            var previous = RenderSystem.getShader();
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            try {
                current.safeGetUniform("Viewport").set((float) w, (float) h, reveal, exit);
                current.safeGetUniform("Scene").set(Math.floorMod(now, 96_000) / 1000f, opacity, fraction, (float) style.ordinal());
                current.safeGetUniform("Accent").set((theme.color >> 16 & 255) / 255f,
                        (theme.color >> 8 & 255) / 255f, (theme.color & 255) / 255f, (float) quality.ordinal());
                RenderSystem.setShader(() -> current);
                var matrix = g.pose().last().pose();
                var buffer = Tesselator.getInstance().getBuilder();
                buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                buffer.vertex(matrix, x, y, 0).uv(0, 0).endVertex();
                buffer.vertex(matrix, x, y + h, 0).uv(0, 1).endVertex();
                buffer.vertex(matrix, x + w, y + h, 0).uv(1, 1).endVertex();
                buffer.vertex(matrix, x + w, y, 0).uv(1, 0).endVertex();
                BufferUploader.drawWithShader(buffer.end());
            } finally {
                RenderSystem.setShader(() -> previous);
                if (!blend) RenderSystem.disableBlend();
                if (depth) RenderSystem.enableDepthTest();
            }
        }
        if (initial) ShanhaiLoadingProfiler.brandMilestone(FIRST_DRAW, started, false);
        return true;
    }

    static int ink(int rgb, float opacity) {
        return Math.round(Math.clamp(opacity, 0, 1) * 255) << 24 | rgb & 0xffffff;
    }
}
