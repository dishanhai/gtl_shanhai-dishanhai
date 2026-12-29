package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RegisterShadersEvent;

import static org.lwjgl.opengl.GL20C.glGetAttribLocation;

/** Optical instrument edges and camera scales. Each quad carries its own state through GUI batching. */
final class HelioliftInstrument {
    private static final String NAME = "heliolift_instrument";
    private static ShaderInstance shader;

    static final int FRAME = 0, INSET = 1, KEY = 2, SOCKET = 3, FINDER = 4, GIMBAL = 5, RULE = 6;
    private static final int METER = 7;
    static final int SEGMENTS = 24;
    private static final int HIGH = 16, SELECTED = 32, HOVER = 64, PRESSED = 128;

    private HelioliftInstrument() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        HelioliftArt.register(event, NAME, DefaultVertexFormat.POSITION_COLOR_TEX, candidate -> {
            int id = candidate.getId();
            // Older packs interpret layer 7 as the attitude sphere. Validate the linked stage as well as its JSON.
            if (StellarShaderInput.acceptsDraw(candidate) && StellarShaderInput.FLOAT.required(candidate, "MeterSegments")
                    && glGetAttribLocation(id, "Position") == 0
                    && glGetAttribLocation(id, "Color") == 1 && glGetAttribLocation(id, "UV0") == 2) {
                candidate.safeGetUniform("MeterSegments").set((float) SEGMENTS);
                shader = candidate;
            } else GTDishanhaiMod.LOGGER.warn("Incompatible Heliolift instrument shader, using plain controls");
        });
    }

    static boolean plate(GuiGraphics g, int x, int y, int width, int height, float scale, int layer,
                         boolean contrast, boolean selected, boolean hovered, boolean pressed) {
        if (shader == null) return false;
        int flags = layer | (contrast ? HIGH : 0) | (selected ? SELECTED : 0)
                | (hovered ? HOVER : 0) | (pressed ? PRESSED : 0);
        quad(g, Layer.TYPE, x, y, width, height, scale, flags, 0, 0, 255);
        return true;
    }

    static void frame(GuiGraphics g, int x, int y, int width, int height, float scale, boolean inset, int radius) {
        if (shader != null) quad(g, Layer.TYPE, x, y, width, height, scale, inset ? INSET : FRAME, radius, 0, 255);
    }

    // The five upper bits carry the number of complete sectors. Never round a partial scan up.
    static int filledSegments(int count, int total) {
        return total <= 0 ? 0 : (int) (Math.clamp(count, 0, total) * (long) SEGMENTS / total);
    }

    static int meterFlags(int count, int total) {
        return METER | (filledSegments(count, total) << 3);
    }

    static boolean meter(GuiGraphics g, int x, int y, int size, float scale, int count, int total, int ink) {
        if (shader == null) return false;
        quad(g, Layer.TYPE, x, y, size, size, scale, meterFlags(count, total),
                ink >> 16 & 255, ink >> 8 & 255, ink & 255);
        return true;
    }

    // A turn occupies 4096 steps. A nominal zero angle is exactly representable.
    static int angle(float radians) {
        return Math.round(radians * (float) (2048 / Math.PI)) & 4095;
    }

    static boolean camera(GuiGraphics g, int x, int y, int width, int height, float scale,
                          boolean contrast, boolean dial, HelioliftCamera lens, float elevation) {
        if (shader == null) return false;
        int layer = dial ? GIMBAL : FINDER;
        int flags = layer | (contrast ? HIGH : 0) | (lens.getZoom() > 1.01f ? SELECTED : 0)
                | (lens.getDragging() ? PRESSED : 0);
        int yaw = angle(lens.getYawOffset()), pitch = angle(elevation);
        quad(g, Layer.TYPE, x, y, width, height, scale, flags, yaw & 255, pitch & 255,
                (yaw >> 8) | ((pitch >> 8) << 4));
        return true;
    }

    // The absolute corner UV is identical on all four vertices. No per-draw uniform changes or flushes.
    static void quad(GuiGraphics g, RenderType layer, int x, int y, int width, int height, float scale,
                     int a, int b, int c, int d) {
        if (width <= 0 || height <= 0) return;
        float u = .5f * width / scale, v = .5f * height / scale;
        var m = g.pose().last().pose();
        var out = g.bufferSource().getBuffer(layer);
        out.vertex(m, x, y, 0).color(a, b, c, d).uv(-u, -v).endVertex();
        out.vertex(m, x, y + height, 0).color(a, b, c, d).uv(-u, v).endVertex();
        out.vertex(m, x + width, y + height, 0).color(a, b, c, d).uv(u, v).endVertex();
        out.vertex(m, x + width, y, 0).color(a, b, c, d).uv(u, -v).endVertex();
    }

    private static final class Layer extends RenderType {
        private static final RenderType TYPE = create(NAME, DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 2048, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Layer() {
            super(NAME, DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 2048,
                    false, false, () -> {}, () -> {});
        }
    }
}
