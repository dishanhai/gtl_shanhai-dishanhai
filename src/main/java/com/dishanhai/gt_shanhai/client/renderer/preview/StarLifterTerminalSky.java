package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFxQuality;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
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

import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;

/** Shared procedural sky for the Star Lifter terminal and engineering archives. */
public final class StarLifterTerminalSky {
    public enum Surface { STELLAR, GROUP, HEAVY_INDUSTRIES }
    private static ShaderInstance shader;
    private static long previousFrame;
    private static double elapsed;
    private static double frameInterval = 16;

    private StarLifterTerminalSky() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_terminal_sky"),
                    DefaultVertexFormat.POSITION_TEX), ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("摘星者终端星空着色器加载失败", failure);
        }
    }

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height) {
        draw(graphics, x, y, width, height, 1);
    }

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height, float reveal) {
        draw(graphics, x, y, width, height, reveal, 1, 0, 0);
    }

    public static void draw(GuiGraphics graphics, int x, int y, int width, int height, float reveal, float opacity,
                            float parallaxX, float parallaxY) {
        draw(graphics, x, y, width, height, reveal, opacity, parallaxX, parallaxY, Surface.STELLAR, 0);
    }

    public static void engineering(GuiGraphics graphics, int x, int y, int width, int height, float reveal,
                                   float opacity, Surface surface, float load) {
        draw(graphics, x, y, width, height, reveal, opacity, 0, 0, surface, load);
    }

    public static void brandTransition(GuiGraphics graphics, int width, int height, float reveal,
                                       float opacity, float industrial) {
        draw(graphics, 0, 0, width, height, reveal, opacity, 0, 0, 1 + industrial, 0);
    }

    private static void draw(GuiGraphics graphics, int x, int y, int width, int height, float reveal, float opacity,
                             float parallaxX, float parallaxY, Surface surface, float load) {
        draw(graphics, x, y, width, height, reveal, opacity, parallaxX, parallaxY, surface.ordinal(), load);
    }

    private static void draw(GuiGraphics graphics, int x, int y, int width, int height, float reveal, float opacity,
                             float parallaxX, float parallaxY, float surface, float load) {
        if (width <= 0 || height <= 0 || opacity <= 0) return;
        var active = shader;
        if (active == null) {
            graphics.fill(x, y, x + width, y + height, Math.round(opacity * 255) << 24 | 0x080d20);
            return;
        }
        long now = motion().nowMs();
        var quality = StarLifterMotion.current();
        long delta = now - previousFrame;
        if (previousFrame != 0 && delta > 0 && delta < 120) {
            frameInterval += (delta - frameInterval) * .07;
        }
        if (previousFrame != 0 && now - previousFrame < 120 && StarLifterVisual.TERMINAL_MOTION.enabled()
                && !UiPreferences.configured().reducedMotion() && quality != StarLifterMotion.REDUCED
                && quality != StarLifterMotion.MINIMAL) {
            elapsed += (now - previousFrame) * (quality == StarLifterMotion.FULL ? .001 : .00042);
        }
        previousFrame = now;
        boolean still = quality == StarLifterMotion.REDUCED || quality == StarLifterMotion.MINIMAL
                || !StarLifterVisual.TERMINAL_MOTION.enabled() || UiPreferences.configured().reducedMotion();
        var preference = StarLifterFxQuality.current();
        int detail = quality == StarLifterMotion.MINIMAL ? 0 : preference == StarLifterFxQuality.ADAPTIVE
                ? (frameInterval > 28 ? 0 : frameInterval > 19 ? 1 : 2) : Math.min(2, preference.ordinal());
        drawShader(graphics, active, x, y, width, height, reveal, opacity, still ? 0 : parallaxX,
                still ? 0 : parallaxY, (float) elapsed, surface, Math.clamp(load, 0, 1), detail);
    }

    private static void drawShader(GuiGraphics graphics, ShaderInstance active, int x, int y, int width, int height,
                                   float reveal, float opacity, float parallaxX, float parallaxY, float time,
                                   float surface, float load, int detail) {
        graphics.flush();
        var preceding = RenderSystem.getShader();
        var blend = opacity < 1 ? new BlendState(glIsEnabled(GL_BLEND), glGetInteger(GL_BLEND_SRC_RGB),
                glGetInteger(GL_BLEND_DST_RGB), glGetInteger(GL_BLEND_SRC_ALPHA), glGetInteger(GL_BLEND_DST_ALPHA)) : null;
        try (var profile = StarLifterProfile.begin("StarLifterUI.Background", true)) {
            if (blend != null) {
                // Native widget batches can change GL blending without changing the last applied shader blend mode.
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            }
            active.safeGetUniform("SkyTime").set(time);
            active.safeGetUniform("SkyAspect").set((float) width / height);
            active.safeGetUniform("SkyReveal").set(reveal);
            active.safeGetUniform("SkyOpacity").set(opacity);
            active.safeGetUniform("SkyParallax").set(parallaxX, parallaxY);
            active.safeGetUniform("EngineeringSurface").set(surface);
            active.safeGetUniform("EngineeringLoad").set(load);
            active.safeGetUniform("EngineeringQuality").set(detail);
            RenderSystem.setShader(() -> active);
            var matrix = graphics.pose().last().pose();
            var quad = Tesselator.getInstance().getBuilder();
            quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            quad.vertex(matrix, x, y + height, 0).uv(0, 1).endVertex();
            quad.vertex(matrix, x + width, y + height, 0).uv(1, 1).endVertex();
            quad.vertex(matrix, x + width, y, 0).uv(1, 0).endVertex();
            quad.vertex(matrix, x, y, 0).uv(0, 0).endVertex();
            BufferUploader.drawWithShader(quad.end());
        } finally {
            RenderSystem.setShader(() -> preceding);
            if (blend != null) blend.restore();
        }
    }

    private record BlendState(boolean enabled, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        void restore() {
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (enabled) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }
}
