package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import static org.lwjgl.opengl.GL20C.*;

/** One buffered quad per beam, with the two lenses shown at opposite ends of the air path. */
final class HelioliftTraceStrip {
    private static final String NAME = "heliolift_trace";
    private static ShaderInstance shader;

    private HelioliftTraceStrip() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        HelioliftArt.register(event, NAME, DefaultVertexFormat.POSITION_COLOR_TEX, candidate -> {
            int id = candidate.getId();
            if (StellarShaderInput.acceptsDraw(candidate)
                    && glGetAttribLocation(id, "Position") == 0 && glGetAttribLocation(id, "Color") == 1
                    && glGetAttribLocation(id, "UV0") == 2) {
                shader = candidate;
            } else GTDishanhaiMod.LOGGER.warn("Heliolift trace shader has an incompatible program");
        });
    }

    /** Completed checks in survey order (source, sink, air cells). -1 means no locatable evidence. */
    static int completed(int count, BeamTrace trace, Status status) {
        int clear = trace.getClear();
        Integer end = trace.getEnd(), fault = trace.getFault();
        if (status == Status.CLEAR) return clear == count && end == null && fault == null ? count + 2 : -1;
        if (end != null) {
            return (status == Status.LENS || status == Status.UNLOADED)
                    && fault == null && clear == 0 && (end == 0 || end == 1) ? end : -1;
        }
        return (status == Status.BLOCKED || status == Status.UNLOADED)
                && fault != null && fault == clear && clear >= 0 && clear < count ? clear + 2 : -1;
    }

    static boolean draw(GuiGraphics g, int x, int y, int width, int height, int count,
                        BeamTrace trace, Status status, boolean contrast) {
        if (shader == null) return false;
        if (width <= 0 || height <= 0 || count <= 0) return true;
        emit(g.bufferSource().getBuffer(Layer.TYPE), g.pose().last().pose(), x, y, width, height,
                count, trace, status, contrast);
        return true;
    }

    static void emit(VertexConsumer out, Matrix4f m, int x, int y, int width, int height, int count,
                     BeamTrace trace, Status status, boolean contrast) {
        // The blueprint limits paths to 32 cells. Keep the reading on the quad so batching
        // cannot leak the next beam's status into a deferred draw. Green 0 means unknown.
        int checked = completed(count, trace, status) + 1;
        int pending = status == Status.UNLOADED ? 255 : 0;
        int high = contrast ? 255 : 0;
        out.vertex(m, x, y, 0).color(count, checked, pending, high).uv(0, 0).endVertex();
        out.vertex(m, x, y + height, 0).color(count, checked, pending, high).uv(0, 1).endVertex();
        out.vertex(m, x + width, y + height, 0).color(count, checked, pending, high).uv(1, 1).endVertex();
        out.vertex(m, x + width, y, 0).color(count, checked, pending, high).uv(1, 0).endVertex();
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
