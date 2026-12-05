// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

import java.io.IOException;

import static org.lwjgl.opengl.GL30C.*;
import static org.lwjgl.opengl.GL31C.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL33C.GL_SAMPLER_BINDING;
import static org.lwjgl.opengl.GL33C.glBindSampler;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PublicObservatoryPass implements AutoCloseable {
    public enum Layer {
        DEEP_SPACE("Observatory.DeepSpace", "DeepSpace"),
        STARS("Observatory.FarStars", "Stars"),
        NEBULA("Observatory.Nebula", "Nebula"),
        BODIES("Observatory.CelestialBodies", "Bodies"),
        GLASS("Observatory.Glazing", "Glass"),
        CABIN("Observatory.Cabin", "Cabin"),
        PROJECTOR("Observatory.Projector", "Projector"),
        COMPOSITE("Observatory.Composite", null),
        CABIN_STRUCTURE("Observatory.CabinStructure", null),
        PROJECTOR_STRUCTURE("Observatory.ProjectorStructure", null);

        private final String stage, reposeStage, sampler;

        Layer(String stage, String sampler) {
            this.stage = stage;
            this.reposeStage = "Repose" + stage.substring("Observatory".length());
            this.sampler = sampler;
        }
    }

    private static final Layer[] SOURCES = {
            Layer.DEEP_SPACE, Layer.STARS, Layer.NEBULA, Layer.BODIES, Layer.GLASS, Layer.CABIN, Layer.PROJECTOR
    };
    private static final Layer[] REPOSE_SOURCES = {
            Layer.DEEP_SPACE, Layer.STARS, Layer.NEBULA, Layer.BODIES, Layer.CABIN
    };
    private static ShaderInstance shader;
    private static final ResourceLocation REPOSE_PLAQUES = new ResourceLocation(GTDishanhaiMod.MOD_ID,
            "textures/branding/repose_plaques.png");
    private static final int STRUCTURE_VERTICES = 36;
    private static final float[] DEPTH_CLEAR = {1f, 0f, 0f, 0f};
    private final Surface[] surfaces = new Surface[SOURCES.length];
    private final Layer[] sceneSources;
    private final boolean repose;
    private final String allocationStage, releaseStage;
    private final int[] viewport = new int[4], scissor = new int[4];
    private final int[] samplerBindings = new int[SOURCES.length + 1], textureBindings = new int[SOURCES.length + 1];
    private final Matrix4f modelView = new Matrix4f();
    private VertexBuffer screenQuad;
    private VertexBuffer structureMesh;
    private boolean plaquesLoaded;
    private int read, write, activeTexture, width, height, quality;
    private int cacheHits, cacheMisses;
    private boolean depth, blend, clipped, framebufferSrgb;
    private boolean depthWrite, cull;
    private int depthFunction;
    private ShaderInstance previous, current;
    private ShaderInstance spectrumGeneration;

    public PublicObservatoryPass() {
        this(false);
    }

    public PublicObservatoryPass(boolean repose) {
        this.repose = repose;
        sceneSources = repose ? REPOSE_SOURCES : SOURCES;
        allocationStage = repose ? "Repose.TargetAllocation" : "Observatory.TargetAllocation";
        releaseStage = repose ? "Repose.TargetRelease" : "Observatory.TargetRelease";
        for (var layer : sceneSources) surfaces[layer.ordinal()] = new Surface();
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "public_observatory"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> shader = loaded);
        } catch (IOException error) {
            GTDishanhaiMod.LOGGER.error("Could not load the public observatory shader", error);
        }
    }

    public static boolean available() { return shader != null; }
    public static Object generation() { return shader; }

    public static int stellarTemperature(int spectrum) {
        return Math.round(StellarSpectrum.profile(spectrum, 0).temperature());
    }

    public static long stellarPhysicalRadiusKm(int spectrum) {
        return Math.round(StellarRadiusController.physicalRadiusKm(spectrum));
    }

    public void begin(GuiGraphics graphics, int width, int height, int quality,
                      float centerX, float centerY, float radius, float[] moon, float[] materials,
                      float[] environment, float[] optics, float yaw, float pitch, float focus,
                      float science, float immersion, float illuminance, float exposure,
                      float cameraX, float cameraY, float aperture, float transmitter) {
        graphics.flush();
        this.width = width;
        this.height = height;
        this.quality = quality;
        cacheHits = cacheMisses = 0;
        modelView.set(RenderSystem.getModelViewMatrix()).mul(graphics.pose().last().pose()).scale(width, height, 1);
        read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        write = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        glGetIntegerv(GL_VIEWPORT, viewport);
        depth = glIsEnabled(GL_DEPTH_TEST);
        depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        depthFunction = glGetInteger(GL_DEPTH_FUNC);
        cull = glIsEnabled(GL_CULL_FACE);
        blend = glIsEnabled(GL_BLEND);
        framebufferSrgb = glIsEnabled(GL_FRAMEBUFFER_SRGB);
        clipped = glIsEnabled(GL_SCISSOR_TEST);
        if (clipped) {
            glGetIntegerv(GL_SCISSOR_BOX, scissor);
            RenderSystem.disableScissor();
        }
        if (framebufferSrgb) glDisable(GL_FRAMEBUFFER_SRGB);
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        previous = RenderSystem.getShader();
        current = shader;
        activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean hasSamplers = StarLifterPreviewSamples.hasSamplerObjects();
        for (int unit = 0; unit < textureUnits(); unit++) {
            GlStateManager._activeTexture(GL_TEXTURE0 + unit);
            textureBindings[unit] = glGetInteger(GL_TEXTURE_BINDING_2D);
            samplerBindings[unit] = hasSamplers ? glGetIntegeri(GL_SAMPLER_BINDING, unit) : 0;
            if (samplerBindings[unit] != 0) glBindSampler(unit, 0);
            current.setSampler(sampler(unit), -1);
        }
        GlStateManager._activeTexture(activeTexture);
        current.safeGetUniform("Body").set(centerX, centerY, radius);
        current.safeGetUniform("Moon").set(moon[0], moon[1], moon[2], moon[3]);
        current.safeGetUniform("BodyMix").set(materials[0], materials[1], materials[2], materials[3]);
        current.safeGetUniform("BodyMixExtra").set(materials[4], materials[5], materials[6], materials[7]);
        current.safeGetUniform("BodyMixDeep").set(materials[8], materials[9], materials[10], materials[11]);
        current.safeGetUniform("StellarMix").set(materials[12], materials[13], materials[14]);
        current.safeGetUniform("Environment").set(environment[0], environment[1], environment[2]);
        current.safeGetUniform("WindowLight").set(centerX, centerY, illuminance, exposure);
        current.safeGetUniform("BackgroundCamera").set(cameraX, cameraY);
        current.safeGetUniform("Presentation").set(aperture, transmitter);
        current.safeGetUniform("Optics").set(optics[0], optics[1], optics[2], optics[3]);
        current.safeGetUniform("Attitude").set(yaw, pitch, focus);
        current.safeGetUniform("Visibility").set(science, immersion);
        current.safeGetUniform("Repose").set(0f, 0f, 0f);
        if (spectrumGeneration != current) {
            applyStellarColor("MainSequence", 3);
            applyStellarColor("RedSupergiant", 5);
            applyStellarColor("BlueSupergiant", 6);
            spectrumGeneration = current;
        }
    }

    public void reposeView(Vector3fc eye, float yaw, float pitch, float lens, Vector3fc key,
                           float lamps, float hush, float ambient, float accent, float warmth, int highlighted, float drink) {
        current.safeGetUniform("Repose").set(1f, lamps, hush);
        current.safeGetUniform("ReposeEye").set(eye.x(), eye.y(), eye.z());
        current.safeGetUniform("ReposeView").set(yaw, pitch, lens);
        current.safeGetUniform("ReposeKey").set(key.x(), key.y(), key.z());
        current.safeGetUniform("ReposeLight").set(ambient, accent, warmth, drink);
        current.safeGetUniform("ReposeHover").set((float) highlighted);
        current.setSampler("Plaques", Minecraft.getInstance().getTextureManager().getTexture(REPOSE_PLAQUES).getId());
        plaquesLoaded = true;
    }

    private int textureUnits() { return SOURCES.length + (repose ? 1 : 0); }

    private static String sampler(int unit) { return unit == SOURCES.length ? "Plaques" : SOURCES[unit].sampler; }

    private String stage(Layer layer) { return repose ? layer.reposeStage : layer.stage; }

    private void applyStellarColor(String uniform, int spectrum) {
        var color = StellarSpectrum.profile(spectrum, 0).light();
        current.safeGetUniform(uniform).set(color.x, color.y, color.z);
    }

    public boolean capture(Layer layer, int pixels, int rate, long now,
                           boolean refresh, float seconds, float x, float y, float projection, float emphasis) {
        var surface = surfaces[layer.ordinal()];
        boolean structure = layer == Layer.CABIN || layer == Layer.PROJECTOR;
        double scale = Math.min(1, Math.sqrt(pixels / (double) (viewport[2] * (long) viewport[3])));
        int targetWidth = Math.max(1, (int) Math.round(viewport[2] * scale));
        int targetHeight = Math.max(1, (int) Math.round(viewport[3] * scale));
        var target = surface.target;
        if (target == null || target.width != targetWidth || target.height != targetHeight) {
            if (target != null) surface.release(releaseStage);
            try (var profile = StarLifterProfile.begin(allocationStage, true)) {
                surface.target = StellarHdr.createTarget(targetWidth, targetHeight, structure);
                surface.hasDepth = structure;
                StarLifterProfile.framebuffer(profile);
                StarLifterProfile.backgroundStorage(profile, surface.bytes());
            }
        } else if (!refresh && surface.generation == current && surface.quality == quality &&
                (rate <= 0 || (now - surface.lastUpdate) * rate < 1000)) {
            cacheHits++;
            return false;
        }
        cacheMisses++;
        surface.target.bindWrite(true);
        draw(layer, seconds, x, y, projection, emphasis, surface.bytes());
        if (structure) drawStructure(layer, seconds);
        surface.generation = current;
        surface.lastUpdate = now;
        surface.quality = quality;
        return true;
    }

    public void present() {
        restoreOutput();
        if (clipped) RenderSystem.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        long storage = 0;
        for (var layer : sceneSources) {
            var source = surfaces[layer.ordinal()];
            current.setSampler(layer.sampler, source.target.getColorTextureId());
            storage += source.bytes();
        }
        draw(Layer.COMPOSITE, 0, 0, 0, 0, 0, storage);
        if (!repose) StarLifterProfile.observatoryCache(cacheHits, cacheMisses);
    }

    private void draw(Layer layer, float seconds, float x, float y,
                      float projection, float emphasis, long storage) {
        try (var profile = StarLifterProfile.begin(stage(layer), true)) {
            current.safeGetUniform("Scene").set(width / (float) height, seconds, (float) quality, (float) layer.ordinal());
            current.safeGetUniform("Camera").set(x, y);
            current.safeGetUniform("Instrument").set(projection, emphasis);
            if (screenQuad == null) {
                screenQuad = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX, buffer -> {
                    buffer.vertex(0, 1, 0).uv(0, 1).endVertex();
                    buffer.vertex(1, 1, 0).uv(1, 1).endVertex();
                    buffer.vertex(1, 0, 0).uv(1, 0).endVertex();
                    buffer.vertex(0, 0, 0).uv(0, 0).endVertex();
                });
            }
            screenQuad.bind();
            try {
                screenQuad.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), current);
            } finally {
                VertexBuffer.unbind();
            }
            StarLifterProfile.draw(profile, 1, 4, 0);
            StarLifterProfile.framebuffer(profile);
            StarLifterProfile.backgroundStorage(profile, storage);
        }
    }

    private void restoreOutput() {
        GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, write);
        RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    private void drawStructure(Layer layer, float seconds) {
        boolean cabin = layer == Layer.CABIN;
        Layer structure = cabin ? Layer.CABIN_STRUCTURE : Layer.PROJECTOR_STRUCTURE;
        int instances = cabin ? 44 : 84;
        int vertices = repose ? ReposeMesh.cabin().vertexCount() : STRUCTURE_VERTICES * instances;
        try (var profile = StarLifterProfile.begin(stage(structure), true)) {
            if (structureMesh == null) {
                structureMesh = repose ? ReposeMesh.cabin().upload() : StarLifterMeshUpload.upload(
                        VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX, buffer -> {
                    int[][] corners = {
                            {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4},
                            {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}
                    };
                    int[] triangles = {0, 1, 2, 0, 2, 3};
                    for (int[] face : corners) {
                        for (int index : triangles) {
                            int vertex = face[index];
                            buffer.vertex((vertex & 1) - .5, ((vertex >> 1) & 1) - .5,
                                    (vertex >> 2) - .5).uv(0, 0).endVertex();
                        }
                    }
                });
            }
            current.safeGetUniform("Scene").set(width / (float) height, seconds, (float) quality, (float) structure.ordinal());
            current.MODEL_VIEW_MATRIX.set(modelView);
            current.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.depthMask(true);
            if (cull) RenderSystem.disableCull();
            try {
                glClearBufferfv(GL_DEPTH, 0, DEPTH_CLEAR);
                structureMesh.bind();
                current.apply();
                if (repose) glDrawArrays(GL_TRIANGLES, 0, vertices);
                else glDrawArraysInstanced(GL_TRIANGLES, 0, STRUCTURE_VERTICES, instances);
            } finally {
                current.clear();
                VertexBuffer.unbind();
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(depthWrite);
                RenderSystem.depthFunc(depthFunction);
                if (cull) RenderSystem.enableCull();
            }
            StarLifterProfile.draw(profile, 1, vertices, 0);
        }
    }

    public void end() {
        restoreOutput();
        if (clipped) RenderSystem.enableScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        if (framebufferSrgb) glEnable(GL_FRAMEBUFFER_SRGB);
        if (depth) RenderSystem.enableDepthTest();
        if (blend) RenderSystem.enableBlend();
        for (int unit = 0; unit < textureUnits(); unit++) {
            current.setSampler(sampler(unit), -1);
            GlStateManager._activeTexture(GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(textureBindings[unit]);
            if (samplerBindings[unit] != 0) glBindSampler(unit, samplerBindings[unit]);
        }
        GlStateManager._activeTexture(activeTexture);
        RenderSystem.setShader(() -> previous);
        current = null;
        previous = null;
    }

    @Override
    public void close() {
        int oldRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), oldWrite = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            spectrumGeneration = null;
            if (screenQuad != null) {
                screenQuad.close();
                screenQuad = null;
            }
            if (structureMesh != null) {
                structureMesh.close();
                structureMesh = null;
            }
            if (plaquesLoaded) {
                Minecraft.getInstance().getTextureManager().release(REPOSE_PLAQUES);
                plaquesLoaded = false;
            }
            for (var layer : sceneSources) {
                var surface = surfaces[layer.ordinal()];
                if (surface.target == null) continue;
                surface.release(releaseStage);
            }
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, oldRead);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldWrite);
        }
    }

    private static final class Surface {
        private TextureTarget target;
        private boolean hasDepth;
        private ShaderInstance generation;
        private int quality;
        private long lastUpdate;

        private void release(String stage) {
            try (var profile = StarLifterProfile.begin(stage, true)) {
                StarLifterProfile.framebuffer(profile);
                StarLifterProfile.backgroundStorage(profile, bytes());
                target.destroyBuffers();
                target = null;
                generation = null;
            }
        }

        private long bytes() { return target.width * (long) target.height * (hasDepth ? 12 : 8); }
    }
}
