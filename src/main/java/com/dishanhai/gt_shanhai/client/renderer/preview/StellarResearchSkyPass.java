package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.*;

/** Draws the procedural sky into a color-only target before compositing the native-resolution GUI. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StellarResearchSkyPass implements AutoCloseable {
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static ShaderInstance shader;
    private TextureTarget target;
    private Parameters rendered;
    private int timerStart, timerEnd, frame, submitted;
    private boolean pending;

    private record Parameters(ShaderInstance shader, float aspect, float time, float parallaxX, float parallaxY,
                              float band, float quality, int effects, float fold, float starType, float reserve, float activity,
                              float startupWave) {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_research_sky"),
                    DefaultVertexFormat.POSITION_TEX), ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Unable to load the research sky shader", failure);
        }
    }

    /** Poll a previous frame's timestamps without waiting for the GPU. A negative value means no new sample. */
    public double gpuSample() {
        frame++;
        if (!pending || frame - submitted < 3 || glGetQueryObjecti(timerEnd, GL_QUERY_RESULT_AVAILABLE) == 0) return -1;
        pending = false;
        return (glGetQueryObjectui64(timerEnd, GL_QUERY_RESULT) -
                glGetQueryObjectui64(timerStart, GL_QUERY_RESULT)) / 1_000_000.0;
    }

    public void draw(GuiGraphics graphics, int x, int y, int width, int height, int pixelsWide, int pixelsHigh,
                     boolean timed, float time, float parallaxX, float parallaxY, float band, float quality,
                     int effects, float fold, float starType, float reserve, float activity, float startupWave,
                     float opacity) {
        if (width <= 0 || height <= 0) return;
        if (shader == null) {
            close();
            graphics.fill(x, y, x + width, y + height, (Math.round(opacity * 255) << 24) | 0x080f21);
            return;
        }
        graphics.flush();
        var next = new Parameters(shader, (float) width / height, time, parallaxX, parallaxY, band, quality, effects, fold,
                starType, reserve, activity, startupWave);
        var preceding = RenderSystem.getShader();
        int precedingTexture = RenderSystem.getShaderTexture(0);
        float[] tint = opacity < 1f ? RenderSystem.getShaderColor().clone() : null;
        boolean blending = tint != null && glIsEnabled(GL_BLEND);
        try {
            if (target == null || target.width != pixelsWide || target.height != pixelsHigh || !next.equals(rendered)) {
                rasterize(next, pixelsWide, pixelsHigh, timed);
            }
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0, target.getColorTextureId());
            if (tint != null) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3] * opacity);
            }
            quad(graphics.pose().last().pose(), x, y, width, height, 1, 0);
        } finally {
            if (tint != null) {
                RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3]);
                if (!blending) RenderSystem.disableBlend();
            }
            RenderSystem.setShader(() -> preceding);
            RenderSystem.setShaderTexture(0, precedingTexture);
        }
    }

    private void rasterize(Parameters params, int width, int height, boolean timed) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try (var stack = MemoryStack.stackPush(); var profile = StarLifterProfile.begin("StarLifterUI.Research", true)) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            if (scissor) glDisable(GL_SCISSOR_TEST);
            try {
                if (target == null) {
                    target = new TextureTarget(width, height, false, Minecraft.ON_OSX);
                    target.setFilterMode(GL_LINEAR);
                } else if (target.width != width || target.height != height) {
                    target.resize(width, height, Minecraft.ON_OSX);
                    target.setFilterMode(GL_LINEAR);
                }
                target.bindWrite(true);
                StarLifterProfile.framebuffer(profile);
                params.shader.safeGetUniform("SkyTime").set(params.time);
                params.shader.safeGetUniform("SkyAspect").set(params.aspect);
                params.shader.safeGetUniform("SkyParallax").set(params.parallaxX, params.parallaxY);
                params.shader.safeGetUniform("ResearchBand").set(params.band);
                params.shader.safeGetUniform("ResearchQuality").set(params.quality);
                params.shader.safeGetUniform("ResearchEffects").set(params.effects);
                params.shader.safeGetUniform("ResearchFold").set(params.fold);
                params.shader.safeGetUniform("StartupWave").set(params.startupWave);
                params.shader.safeGetUniform("StellarState").set(params.starType, params.reserve, params.activity);
                RenderSystem.setShader(params::shader);
                boolean query = timed && beginTiming();
                try {
                    quad(IDENTITY, 0, 0, 1, 1, 0, 1);
                } finally {
                    if (query) {
                        glQueryCounter(timerEnd, GL_TIMESTAMP);
                        submitted = frame;
                        pending = true;
                    }
                }
                StarLifterProfile.draw(profile, 1, 4, 0);
                rendered = params;
            } finally {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                RenderSystem.viewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                if (scissor) glEnable(GL_SCISSOR_TEST);
            }
        }
    }

    private boolean beginTiming() {
        if (pending || frame - submitted < 8) return false;
        var caps = GL.getCapabilities();
        if (!caps.OpenGL33 && !caps.GL_ARB_timer_query) return false;
        if (timerStart == 0) {
            timerStart = glGenQueries();
            timerEnd = glGenQueries();
        }
        glQueryCounter(timerStart, GL_TIMESTAMP);
        return true;
    }

    private static void quad(Matrix4f matrix, int x, int y, int width, int height, float top, float bottom) {
        var quad = Tesselator.getInstance().getBuilder();
        quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.vertex(matrix, x, y + height, 0).uv(0, bottom).endVertex();
        quad.vertex(matrix, x + width, y + height, 0).uv(1, bottom).endVertex();
        quad.vertex(matrix, x + width, y, 0).uv(1, top).endVertex();
        quad.vertex(matrix, x, y, 0).uv(0, top).endVertex();
        BufferUploader.drawWithShader(quad.end());
    }

    @Override
    public void close() {
        if (target != null) {
            int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            target.destroyBuffers();
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            target = null;
        }
        if (timerStart != 0) {
            glDeleteQueries(timerStart);
            glDeleteQueries(timerEnd);
            timerStart = timerEnd = 0;
        }
        pending = false;
        frame = submitted = 0;
        rendered = null;
    }
}
