package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport;
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaRenderer.Layers;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;

import static java.lang.Math.*;
import static org.lwjgl.opengl.GL31.*;

/** One transparent model layer. The terminal can change sky without touching a paused model's depth or colour. */
public final class AsteriaPreview {
    private static final float[] CLEAR = {0, 0, 0, 0}, FAR = {1};
    private static TextureTarget target;
    private static View rendered;
    private static boolean unavailable;

    private AsteriaPreview() {}

    record View(int width, int height, float yaw, float pitch, float zoom, Layers layers, AsteriaCycle.Frame frame) {
        Matrix4f pose() {
            var camera = new Matrix4f().translation(0, 0, -500)
                    .rotateX((float) toRadians(pitch)).rotateY((float) toRadians(-yaw));
            if (layers == Layers.BRIDGE) camera.translate(0, 4, -141);
            return camera;
        }

        Matrix4f projection(Matrix4f pose) {
            double aspect = width / (double) height;
            double right = extent(pose.m00(), pose.m10(), pose.m20());
            double up = extent(pose.m01(), pose.m11(), pose.m21());
            float h = (float) (max(up, right / aspect) / (.89 * zoom)), w = (float) (aspect * h);
            return new Matrix4f().setOrtho(-w, w, -h, h, 0, 1000);
        }

        // Support of each annulus along the camera's right/up axes, including the stationary bridge.
        private double extent(double x, double y, double z) {
            if (layers == Layers.ORE) return 36;
            double bridge = 23 * abs(x) + 13 * abs(y) + 10 * abs(z);
            if (layers == Layers.BRIDGE) return max(bridge, 16);
            double main = 129 * sqrt(max(0, 1 - y * y)) + 23 * abs(y);
            if (layers == Layers.EQUATOR) return max(main, 75);
            double normal = abs(-.70062927 * x + .5 * y - .50903696 * z);
            double outer = 172 * sqrt(max(0, 1 - normal * normal)) + 12 * normal;
            if (layers == Layers.OBLIQUE) return max(outer, 80);
            return max(max(main, outer), abs(-4 * y + 141 * z) + bridge);
        }
    }

    /** Native GUI coordinates and degrees. Focus 0..4 selects all, equator, oblique, ore and bridge. */
    public static boolean draw(GuiGraphics graphics, int x, int y, int width, int height, float yaw, float pitch,
                               float zoom, int focus, double ticks, float progress, boolean working, boolean reduced,
                               float intake) {
        if (unavailable || width <= 0 || height <= 0 || Minecraft.getInstance().gameRenderer.blitShader == null)
            return false;
        Layers layers = switch (focus) {
            case 1 -> Layers.EQUATOR;
            case 2 -> Layers.OBLIQUE;
            case 3 -> Layers.ORE;
            case 4 -> Layers.BRIDGE;
            default -> Layers.ALL;
        };
        var frame = AsteriaCycle.previewFrame(progress, ticks, working, reduced, intake);
        graphics.flush();
        int program = glGetInteger(GL_CURRENT_PROGRAM), vbo = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try (var bindings = new RenderTargetBindings(); var state = new AsteriaRenderer.State()) {
            GlStateManager._activeTexture(GL_TEXTURE0);
            int[] viewport = new int[4];
            glGetIntegerv(GL_VIEWPORT, viewport);
            double scale = TerminalViewport.rasterDensity(width, height, graphics.guiWidth(), graphics.guiHeight(),
                    viewport[2], viewport[3], 2048);
            int w = max(1, (int) round(width * scale)), h = max(1, (int) round(height * scale));
            var view = new View(w, h, yaw, pitch, Math.clamp(zoom, .6f, 2f), layers, frame);
            if (!view.equals(rendered)) {
                rendered = null;
                if (!render(view, bindings, viewport)) {
                    unavailable = true;
                    return false;
                }
                rendered = view;
            }
            composite(graphics, x, y, x + width, y + height);
            return true;
        } catch (RuntimeException failure) {
            unavailable = true;
            GTDishanhaiMod.LOGGER.warn("ASTERIA terminal preview unavailable", failure);
            return false;
        } finally {
            BufferUploader.invalidate();
            GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, vbo);
            GlStateManager._glUseProgram(program);
        }
    }

    private static boolean render(View view, RenderTargetBindings bindings, int[] viewport) {
        boolean clipped = glIsEnabled(GL_SCISSOR_TEST);
        int[] clip = new int[4];
        if (clipped) glGetIntegerv(GL_SCISSOR_BOX, clip);
        try {
            if (clipped) RenderSystem.disableScissor();
            RenderSystem.depthMask(true);
            if (target == null || target.width != view.width || target.height != view.height) {
                // TextureTarget.resize internally clears the new attachments and changes the global clear colour.
                float[] color = new float[4];
                glGetFloatv(GL_COLOR_CLEAR_VALUE, color);
                double depth = glGetDouble(GL_DEPTH_CLEAR_VALUE);
                try (var unpack = new TextureUnpack2D()) {
                    if (target == null) target = new TextureTarget(view.width, view.height, true, Minecraft.ON_OSX);
                    else {
                        bindings.retiring(target);
                        target.resize(view.width, view.height, Minecraft.ON_OSX);
                    }
                    target.setFilterMode(GL_LINEAR);
                } finally {
                    GlStateManager._clearColor(color[0], color[1], color[2], color[3]);
                    GlStateManager._clearDepth(depth);
                }
            }
            target.bindWrite(true);
            glClearBufferfv(GL_COLOR, 0, CLEAR);
            glClearBufferfv(GL_DEPTH, 0, FAR);
            var pose = view.pose();
            return AsteriaRenderer.drawPreview(view.frame, pose, view.projection(pose), view.layers);
        } finally {
            bindings.restoreFramebuffers();
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (clipped) RenderSystem.enableScissor(clip[0], clip[1], clip[2], clip[3]);
        }
    }

    // Vanilla's screen blit keeps additive beam and halo RGB even on zero-alpha pixels.
    private static void composite(GuiGraphics graphics, int left, int top, int right, int bottom) {
        var blit = Minecraft.getInstance().gameRenderer.blitShader;
        blit.setSampler("DiffuseSampler", target.getColorTextureId());
        blit.safeGetUniform("ModelViewMat").set(new Matrix4f());
        blit.safeGetUniform("ProjMat").set(new Matrix4f().setOrtho2D(0, graphics.guiWidth(), graphics.guiHeight(), 0));
        blit.safeGetUniform("ColorModulator").set(1f, 1f, 1f, 1f);
        try {
            blit.apply();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buffer.vertex(left, bottom, 0).uv(0, 0).color(255, 255, 255, 255).endVertex();
            buffer.vertex(right, bottom, 0).uv(1, 0).color(255, 255, 255, 255).endVertex();
            buffer.vertex(right, top, 0).uv(1, 1).color(255, 255, 255, 255).endVertex();
            buffer.vertex(left, top, 0).uv(0, 1).color(255, 255, 255, 255).endVertex();
            BufferUploader.draw(buffer.end());
        } finally {
            blit.clear();
        }
    }

    public static void release() {
        rendered = null;
        unavailable = false;
        if (target == null) return;
        try (var bindings = new RenderTargetBindings()) {
            bindings.useUnitZero();
            bindings.retiring(target);
            target.destroyBuffers();
            target = null;
        }
    }
}
