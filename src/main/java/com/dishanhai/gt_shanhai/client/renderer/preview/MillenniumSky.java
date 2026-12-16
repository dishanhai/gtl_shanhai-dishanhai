package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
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

    private MillenniumSky() {}

    public static int theme() { return ShanhaiUiClientConfig.millenniumSky(); }
    public static int nextTheme() { return ShanhaiUiClientConfig.nextMillenniumSky(); }
    public static void cycle() { ShanhaiUiClientConfig.cycleMillenniumSky(); }

    public static int effectiveTheme() {
        return shader == null || UiPreferences.configured().highContrast() ? 2 : theme();
    }

    // A visit to the research board can select a local theme without writing the terminal preference.
    static int effectiveTheme(int requested) {
        int current = effectiveTheme();
        return current == 2 || requested < 0 || requested > 3 ? current : requested;
    }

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
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
        tone.set(amount);
        try {
            paint(pass);
        } finally {
            tone.set(0f);
        }
        // The private scene pass restores the caller's depth/blend state.
    }

    private static void paint(ShaderInstance pass) {
        if (triangle == null) triangle = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION, out -> {
                    out.vertex(-1, -1, 0).endVertex();
                    out.vertex(3, -1, 0).endVertex();
                    out.vertex(-1, 3, 0).endVertex();
                });
        pass.apply();
        try {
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
        if (pass == null || active == 2) return false;
        try {
            double phase = reduced ? 0 : (tick % 2400) / 2400;
            double angle = Math.TAU * phase;
            pass.safeGetUniform("Stage").set((float) width, (float) height, cx, cy);
            pass.safeGetUniform("Tide").set((float) Math.sin(angle), (float) Math.cos(angle));
            pass.safeGetUniform("Theme").set(active);
            if (active == 3) pass.safeGetUniform("Epoch").set((float) phase);
            RenderSystem.depthMask(false);
            try {
                paint(pass);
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
