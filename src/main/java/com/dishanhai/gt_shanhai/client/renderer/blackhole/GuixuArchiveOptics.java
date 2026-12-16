// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.blackhole;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.config.GuixuClientConfig;
import com.dishanhai.gt_shanhai.config.KerrRenderConfig.Effects;
import com.dishanhai.gt_shanhai.config.KerrRenderConfig.Parameter;
import com.dishanhai.gt_shanhai.config.KerrRenderConfig.Quality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.io.IOException;

import static org.lwjgl.opengl.GL33C.*;

/** A reader-owned camera and render target for the production Guixu optical passes. */
public final class GuixuArchiveOptics implements AutoCloseable {
    public record Body(float x, float y, float radius, float light) {}

    private final KerrRenderPass blackPass = new KerrRenderPass();
    private final KerrRenderPass whitePass = new KerrRenderPass();
    private final WhiteHoleRenderState.Session white = new WhiteHoleRenderState.Session(20261126L);
    private final Layer blackLayer = new Layer();
    private final Layer whiteLayer = new Layer();
    private BlackHoleLensRenderer.ExteriorShader shader;
    private Presentation presentation;
    private boolean preferWhite, failed, requestedHorizon;

    private record Look(Effects effects, int quality, boolean moving, float halo, boolean featured, boolean horizon) {}

    private static final class Layer {
        TextureTarget image;
        Body body;
        Look look;
        long updatedAt;

        boolean fits(int w, int h) {
            return image != null && image.width == w && image.height == h;
        }

        boolean due(Body next, Look style, int w, int h, long now, long interval, boolean active) {
            return next.light >= .025f && (!fits(w, h) || active && (!style.equals(look)
                    || (style.moving ? now - updatedAt >= interval : !next.equals(body))));
        }

        boolean visible(Body next, int w, int h) {
            return next.light >= .025f && fits(w, h);
        }

        void close() { if (image != null) image.destroyBuffers(); }
    }

    // Choose at most one pass; alternating when both are due prevents starvation.
    static int pickLayer(boolean blackDue, boolean whiteDue, boolean preferWhite) {
        if (whiteDue && (!blackDue || preferWhite)) return 2;
        return blackDue ? 1 : 0;
    }

    public GuixuArchiveOptics() {
        white.applyCinematicPreset();
        white.automaticExposure = false;
    }

    public void render(GuiGraphics graphics, int width, int height, int quality, boolean moving,
                       boolean active, double time, Body blackBody, Body whiteBody, float opacity, float halo,
                       boolean featured) {
        if (failed || opacity <= .02f) return;
        Effects effects = GuixuClientConfig.opticsEffects();
        int limit = featured
                ? switch (quality) { case 0 -> 760; case 1 -> 1280; default -> 1560; }
                : switch (quality) { case 0 -> 480; case 1 -> 640; default -> 1040; };
        if (!effects.highResolutionSampling()) limit = Math.min(640, limit);
        float scale = Math.min((float) limit / width, (float) limit * .72f / height);
        if (!effects.highResolutionSampling()) {
            scale = Math.min(scale, Math.max(1f, .5f * (float) Minecraft.getInstance().getWindow().getGuiScale()));
        }
        int w = Math.max(1, Math.round(width * scale));
        int h = Math.max(1, Math.round(height * scale));
        long now = System.nanoTime();
        long interval = featured
                ? 240_000_000L
                : switch (quality) { case 0 -> 200_000_000L; case 1 -> 166_000_000L; default -> 80_000_000L; };
        Look look = new Look(effects, quality, moving, halo, featured, GuixuClientConfig.horizonOptics());
        int next = pickLayer(blackLayer.due(blackBody, look, w, h, now, interval, active),
                whiteLayer.due(whiteBody, look, w, h, now, interval, active), preferWhite);
        if (next == 0 && !blackLayer.visible(blackBody, w, h) && !whiteLayer.visible(whiteBody, w, h)) return;
        graphics.flush();
        try (var state = new State(next != 0)) {
            if (next != 0) {
                boolean outward = next == 2;
                Layer layer = outward ? whiteLayer : blackLayer;
                Body body = outward ? whiteBody : blackBody;
                if (layer.image == null) {
                    layer.image = new TextureTarget(w, h, false, false);
                    layer.image.setClearColor(0, 0, 0, 0);
                } else if (!layer.fits(w, h)) layer.image.resize(w, h, false);
                layer.image.setFilterMode(GL_LINEAR);
                layer.image.clear(false);
                layer.image.bindWrite(true);
                if (shader != null && requestedHorizon != look.horizon) {
                    shader.close();
                    shader = null;
                }
                requestedHorizon = look.horizon;
                if (shader == null && look.horizon) shader = BlackHoleLensRenderer.tryHorizon();
                if (shader == null) shader = new BlackHoleLensRenderer.ExteriorShader(
                        new ResourceLocation(GTDishanhaiMod.MOD_ID, "guixu_blackhole"));
                Quality sampling = switch (quality) { case 0 -> Quality.COMPATIBILITY; case 1 -> Quality.LOW; default -> Quality.MEDIUM; };
                if (!outward && quality < 2 && !featured) sampling = Quality.COMPATIBILITY;
                var projection = new Matrix4f().perspective((float) Math.toRadians(54), (float) w / h, .05f, 160f);
                var inverse = new Matrix4f(projection).invert();
                WhiteHoleRenderState.Frame emission = WhiteHoleRenderState.Frame.NONE;
                if (outward) {
                    try (var profile = StarLifterProfile.begin("GuixuArchive.OutflowUpdate", false)) {
                        emission = white.sample(time, !moving);
                    }
                }
                try (var profile = StarLifterProfile.begin(outward ? "GuixuArchive.WhiteOptics" : "GuixuArchive.BlackOptics", true)) {
                    draw(layer.image, outward ? whitePass : blackPass, body, emission, projection, inverse, sampling, time, now, halo);
                }
                layer.body = body;
                layer.look = look;
                layer.updatedAt = now;
                preferWhite = !outward;
                state.restoreTarget();
            }
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            if (presentation == null) presentation = new Presentation();
            boolean showBlack = blackLayer.visible(blackBody, w, h), showWhite = whiteLayer.visible(whiteBody, w, h);
            presentation.setSampler("BlackLayer", showBlack ? blackLayer.image.getColorTextureId() : null);
            presentation.setSampler("WhiteLayer", showWhite ? whiteLayer.image.getColorTextureId() : null);
            presentation.safeGetUniform("LayerMask").set(showBlack ? 1f : 0f, showWhite ? 1f : 0f);
            presentation.safeGetUniform("Opacity").set(opacity);
            RenderSystem.setShader(() -> presentation);
            var pose = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.vertex(pose, 0, height, 0).uv(0, 0).endVertex();
            buffer.vertex(pose, width, height, 0).uv(1, 0).endVertex();
            buffer.vertex(pose, width, 0, 0).uv(1, 1).endVertex();
            buffer.vertex(pose, 0, 0, 0).uv(0, 1).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } catch (IOException | RuntimeException e) {
            failed = true;
            GTDishanhaiMod.LOGGER.warn("Guixu archive optical background failed", e);
        }
    }

    private void draw(TextureTarget image, KerrRenderPass pass, Body body, WhiteHoleRenderState.Frame emission, Matrix4f projection,
                      Matrix4f inverse, Quality quality, double time, long now, float halo) throws IOException {
        if (body.light < .025f) return;
        boolean outward = emission.mix() > 0;
        var frame = new BlackHoleLensRenderer.Frame();
        frame.screenW = image.width;
        frame.screenH = image.height;
        frame.view = new Matrix4f().get(new float[16]);
        frame.proj = projection.get(new float[16]);
        frame.forwardDist = 28;
        frame.tanHalfFov = 1 / projection.m11();
        frame.bhView = new float[]{(2 * body.x - 1) * 28 / projection.m00(),
                (1 - 2 * body.y) * 28 / projection.m11(), -28};
        frame.center = new double[]{frame.bhView[0], frame.bhView[1], frame.bhView[2]};
        frame.camPos = new double[3];
        frame.dist = Math.sqrt(frame.center[0] * frame.center[0] + frame.center[1] * frame.center[1] + 28 * 28);
        frame.rsBlocks = 2 * frame.forwardDist * frame.tanHalfFov * body.radius / 2.55;
        frame.screenR = body.radius * frame.screenH;
        frame.holeScreen = new double[]{body.x * frame.screenW, (1 - body.y) * frame.screenH, 0};
        double extent = frame.screenR * (outward ? 3.7 : shader.horizon ? 5.8 : 4.3);
        frame.rectX0 = Math.max(0, Math.floor(frame.holeScreen[0] - extent));
        frame.rectY0 = Math.max(0, Math.floor(frame.holeScreen[1] - extent));
        frame.rectW = Math.min(frame.screenW, Math.ceil(frame.holeScreen[0] + extent)) - frame.rectX0;
        frame.rectH = Math.min(frame.screenH, Math.ceil(frame.holeScreen[1] + extent)) - frame.rectY0;
        if (frame.rectW < 1 || frame.rectH < 1) return;
        frame.mode = outward ? BlackHoleTuning.RenderMode.WHITE_HOLE : BlackHoleTuning.RenderMode.KERR;
        frame.white = emission;
        // Use the white-hole production compositor with its sky and outward particle atlas.
        frame.whiteDemo = outward;
        frame.stampNanos = now;
        frame.diskHeat = 1;
        var values = new double[Parameter.values().length];
        for (var setting : Parameter.values()) values[setting.ordinal()] = setting.initial;
        values[Parameter.SPIN.ordinal()] = outward ? emission.spin() : Parameter.SPIN.initial;
        values[Parameter.TEMPERATURE.ordinal()] = !outward && quality == Quality.COMPATIBILITY ? 9400 : 5600;
        values[Parameter.EXPOSURE.ordinal()] = body.light * (outward ? .66 : 1.05);
        values[Parameter.BLOOM.ordinal()] = body.light * halo * (outward ? .12 : .14);
        frame.kerr = new KerrControls.Frame(values, time * 6, quality, false, 0,
                quality.scale, quality.tolerance, quality.steps, 1, 0, .22f, 0);
        frame.geometry = frame.kerr.geometry();
        float[] axis = outward ? new float[]{0, .87f, .493f} : new float[]{.23f, .94f, .251f};
        float[] equator = outward ? new float[]{1, 0, 0} : new float[]{.971f, -.238f, 0};
        try {
            pass.beginFrame(frame, shader.horizon);
            shader.setSampleBackground(true);
            shader.safeGetUniform("uStrength").set((float) BlackHoleLensSpec.DEFLECT_GAIN);
            shader.safeGetUniform("uKerrDepth").set(0f);
            shader.safeGetUniform("uDepthGate").set(0f);
            shader.safeGetUniform("uWhiteSceneDepth").set(0f);
            shader.safeGetUniform("uShadowPixels").set((float) frame.screenR);
            pass.draw(image, shader, frame, inverse, axis, equator, BlackHoleLensSpec.DISK_GAIN, 0, true);
            pass.resolveFootprints(image, shader, frame);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            var buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            float x0 = (float) (frame.rectX0 * 2 / frame.screenW - 1);
            float y0 = (float) (frame.rectY0 * 2 / frame.screenH - 1);
            float x1 = (float) ((frame.rectX0 + frame.rectW) * 2 / frame.screenW - 1);
            float y1 = (float) ((frame.rectY0 + frame.rectH) * 2 / frame.screenH - 1);
            buffer.vertex(x0, y0, 0).endVertex();
            buffer.vertex(x1, y0, 0).endVertex();
            buffer.vertex(x1, y1, 0).endVertex();
            buffer.vertex(x0, y1, 0).endVertex();
            RenderSystem.setShader(() -> shader);
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            pass.finishTiming();
        }
    }

    @Override
    public void close() {
        if (presentation != null) presentation.close();
        if (shader != null) shader.close();
        blackLayer.close();
        whiteLayer.close();
        blackPass.close();
        whitePass.close();
    }

    private static final class Presentation extends ShaderInstance {
        Presentation() throws IOException {
            super(Minecraft.getInstance().getResourceManager(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "guixu_archive_present"), DefaultVertexFormat.POSITION_TEX);
        }

        @Override
        public void apply() {
            super.apply();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    private static final class State implements AutoCloseable {
        private final int read, draw;
        private final int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        private final int[] viewport;
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND),
                cull = glIsEnabled(GL_CULL_FACE), depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        private final int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB),
                srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        private final float[] color = RenderSystem.getShaderColor().clone();

        State(boolean offscreen) {
            read = offscreen ? glGetInteger(GL_READ_FRAMEBUFFER_BINDING) : 0;
            draw = offscreen ? glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) : 0;
            viewport = offscreen ? new int[4] : null;
            if (offscreen) glGetIntegerv(GL_VIEWPORT, viewport);
        }

        void restoreTarget() {
            if (viewport == null) return;
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }

        @Override
        public void close() {
            restoreTarget();
            RenderSystem.activeTexture(unit);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            RenderSystem.depthMask(depthMask);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        }
    }
}
