package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumResearchSky;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.GL_ONE;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_ZERO;

/** The terminal's colour-only sky. It never participates in world rendering or depth picking. */
public final class MillenniumSky {
    private static ShaderInstance shader;
    private static VertexBuffer triangle;
    private static int displayed = 2;
    private static int previous = 2;
    private static float blend = 1;

    private MillenniumSky() {}

    public static int theme() { return ShanhaiUiClientConfig.millenniumSky(); }
    public static int nextTheme() { return ShanhaiUiClientConfig.nextMillenniumSky(); }
    public static void cycle() { ShanhaiUiClientConfig.cycleMillenniumSky(); }

    public static void begin(boolean reduced, boolean busy) {
        boolean dark = shader == null || UiPreferences.configured().highContrast()
                || ShanhaiUiClientConfig.WorkbenchEffect.HIGH_CONTRAST.enabled();
        displayed = MillenniumResearchSky.update(dark ? 2 : theme(), Util.getMillis(), reduced || dark, busy);
        previous = MillenniumResearchSky.previous();
        blend = MillenniumResearchSky.transition();
    }

    public static int effectiveTheme() { return shader == null ? 2 : displayed; }
    public static int previousTheme() { return previous; }
    public static float transition() { return blend; }
    public static int transitionStyle() { return MillenniumResearchSky.style(); }

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_sky"),
                    DefaultVertexFormat.POSITION), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium sky unavailable, retaining the clear colour", error);
        }
    }

    static void release() {
        if (triangle != null) triangle.close();
        triangle = null;
    }

    public static boolean canTemper() {
        return shader != null && shader.getUniform("ReadScrim") != null;
    }

    // The same triangle as the sky, after real geometry. No texture input, no second scene
    // target, no read and write of a shared colour attachment. Glass borrows the finished scene.
    static void temper(float amount) {
        var pass = shader;
        var tone = pass == null ? null : pass.getUniform("ReadScrim");
        if (tone == null || amount <= 0f) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        tone.set(amount);
        try {
            paint(pass, true);
        } finally {
            tone.set(0f);
        }
        // The private scene pass restores the caller's depth/blend state.
    }

    private static void paint(ShaderInstance pass, boolean scrim) {
        if (triangle == null) triangle = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION, out -> {
                    out.vertex(-1, -1, 0).endVertex();
                    out.vertex(3, -1, 0).endVertex();
                    out.vertex(-1, 3, 0).endVertex();
                });
        pass.apply();
        try {
            // Applying the sky shader installs its opaque blend mode. The reading veil
            // runs after the model and must instead preserve the colour underneath it.
            if (scrim) {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
            }
            triangle.bind();
            triangle.draw();
        } finally {
            VertexBuffer.unbind();
            pass.clear();
        }
    }

    /** Called on a cleared, writable LEQUAL target before the model viewport is installed. */
    static boolean draw(int width, int height, float cx, float cy, boolean reduced, double tick) {
        return draw(width, height, cx, cy, reduced, tick, effectiveTheme());
    }

    static boolean draw(int width, int height, float cx, float cy, boolean reduced, double tick, int active) {
        var pass = shader;
        if (pass == null || active == 2 && blend >= 1f) return false;
        try {
            double phase = reduced ? 0 : (tick % 2400) / 2400;
            double angle = Math.TAU * phase;
            pass.safeGetUniform("Stage").set((float) width, (float) height, cx, cy);
            pass.safeGetUniform("Tide").set((float) Math.sin(angle), (float) Math.cos(angle));
            pass.safeGetUniform("Theme").set(active);
            pass.safeGetUniform("Epoch").set((float) phase);
            pass.safeGetUniform("PreviousTheme").set(previous);
            pass.safeGetUniform("Transition").set(blend);
            pass.safeGetUniform("TransitionStyle").set(transitionStyle());
            RenderSystem.depthMask(false);
            try {
                paint(pass, false);
            } finally {
                RenderSystem.depthMask(true);
            }
            return true;
        } catch (RuntimeException error) {
            shader = null;
            GTDishanhaiMod.LOGGER.warn("Millennium sky disabled until resource reload", error);
            return false;
        }
    }
}
