package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosSkyPlan;
import com.mojang.blaze3d.shaders.ProgramManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

import static org.lwjgl.opengl.GL33C.*;

/** Opaque LDR sky in the terminal's own scene target; does not sample or bind a framebuffer. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ChaosCatalogSky {
    private static final int[] VIEWPORT = new int[4];
    private static ShaderInstance gas, stars;
    private static ChaosSkyCatalog catalog;
    private static int vao, vbo;

    private ChaosCatalogSky() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        gas = null;
        stars = null;
        catalog = null;
        if (vao != 0) {
            glDeleteVertexArrays(vao);
            glDeleteBuffers(vbo);
            vao = vbo = 0;
        }
        try (var data = event.getResourceProvider().open(asset("star_catalog/chaos_hyg_v44.bin"))) {
            catalog = ChaosSkyCatalog.read(data);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), asset("chaos_sky_gas"),
                    DefaultVertexFormat.POSITION_TEX), ready -> gas = ready);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), asset("chaos_sky_stars"),
                    DefaultVertexFormat.POSITION_TEX), ready -> stars = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Chaos terminal HYG sky unavailable; using dark background", failure);
        }
    }

    private static ResourceLocation asset(String path) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, path);
    }

    static void draw(GuiGraphics g, int width, int height, long age, boolean low, boolean reduced, boolean linked,
                     ChaosSkyPresentation observation, long tick) {
        if (width <= 0 || height <= 0) return;
        if (gas == null || stars == null || catalog == null) {
            g.fill(0, 0, width, height, 0xff070c16);
            return;
        }
        g.flush();
        glGetIntegerv(GL_VIEWPORT, VIEWPORT);
        if (VIEWPORT[2] <= 0 || VIEWPORT[3] <= 0) return;
        float aspect = VIEWPORT[2] / (float) VIEWPORT[3];
        float pointScale = Math.clamp(VIEWPORT[3] / 640f, .95f, 1.9f);
        var camera = ChaosSkyCatalog.camera(observation.ageMillis(tick, age, reduced), reduced);
        int count = low ? catalog.lowCount() : ChaosSkyCatalog.COUNT;
        float light = linked ? 1f : .58f;

        int program = glGetInteger(GL_CURRENT_PROGRAM);
        int oldVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND), cull = glIsEnabled(GL_CULL_FACE);
        boolean points = glIsEnabled(GL_PROGRAM_POINT_SIZE);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        int eq = glGetInteger(GL_BLEND_EQUATION_RGB), eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        // This pass uses a private VAO, so BufferUploader must not assume that it still owns the binding.
        BufferUploader.reset();
        try {
            if (vao == 0) uploadCatalog();
            glBindVertexArray(vao);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            applyObservation(observation, tick, reduced);
            applyCamera(gas, camera, aspect, light);
            gas.safeGetUniform("SkyPhase").set(camera.phase());
            gas.safeGetUniform("SkyDetail").set(low ? 0f : 1f);
            try (var sample = StarLifterProfile.begin("Chaos.Terminal.CatalogGas", true)) {
                gas.apply();
                try {
                    RenderSystem.disableBlend();
                    glDrawArrays(GL_TRIANGLES, 0, 3);
                    StarLifterProfile.draw(sample, 1, 3, 0);
                } finally {
                    gas.clear();
                }
            }

            applyCamera(stars, camera, aspect, light);
            stars.safeGetUniform("PointScale").set(pointScale);
            try (var sample = StarLifterProfile.begin("Chaos.Terminal.CatalogStars", true)) {
                stars.apply();
                try {
                    RenderSystem.enableBlend();
                    glBlendEquation(GL_FUNC_ADD);
                    RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
                    if (!points) glEnable(GL_PROGRAM_POINT_SIZE);
                    glDrawArrays(GL_POINTS, 0, count);
                    StarLifterProfile.draw(sample, 1, count, 0);
                } finally {
                    stars.clear();
                }
            }
        } finally {
            if (!points) glDisable(GL_PROGRAM_POINT_SIZE);
            if (depth) RenderSystem.enableDepthTest();
            if (cull) RenderSystem.enableCull();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            glBlendEquationSeparate(eq, eqA);
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            glBindVertexArray(oldVao);
            ProgramManager.glUseProgram(program);
        }
    }

    private static void applyObservation(ChaosSkyPresentation observation, long tick, boolean reduced) {
        float seeded = observation.legacy() ? 0f : 1f;
        gas.safeGetUniform("SkySeeded").set(seeded);
        stars.safeGetUniform("SkySeeded").set(seeded);
        if (seeded == 0f) return;
        float quasar = observation.weight(0, tick, reduced), hole = observation.weight(1, tick, reduced);
        float pulsar = observation.weight(2, tick, reduced), remnant = observation.weight(3, tick, reduced);
        gas.safeGetUniform("SkyWeights").set(quasar, hole, pulsar, remnant);
        stars.safeGetUniform("SkyWeights").set(quasar, hole, pulsar, remnant);
        gas.safeGetUniform("SkyLensWeight").set(observation.weight(4, tick, reduced));
        gas.safeGetUniform("SkyWeather").set(observation.weather(tick, reduced));
        if (!observation.ready()) return;
        setPose(gas, "SkyQuasarPose", observation.body(0));
        setPose(gas, "SkyHolePose", observation.body(1));
        setPose(stars, "SkyHolePose", observation.body(1));
        setPose(gas, "SkyPulsarPose", observation.body(2));
        setPose(stars, "SkyPulsarPose", observation.body(2));
        setPose(gas, "SkySupernovaPose", observation.body(3));
        setPose(gas, "SkyLensPose", observation.body(4));
        gas.safeGetUniform("SkyPhaseOffsets").set(observation.phaseOffset(0, reduced), observation.phaseOffset(1, reduced),
                observation.phaseOffset(2, reduced), observation.phaseOffset(3, reduced));
    }

    private static void setPose(ShaderInstance shader, String uniform, ChaosSkyPlan.Pose body) {
        shader.safeGetUniform(uniform).set(body.x(), body.y(), body.z(), body.tanRadius());
    }

    private static void applyCamera(ShaderInstance shader, ChaosSkyCatalog.Camera camera, float aspect, float light) {
        shader.safeGetUniform("SkyCamera").set(camera.cosRa(), camera.sinRa(), camera.cosDec(), camera.sinDec());
        shader.safeGetUniform("SkyOptics").set(ChaosSkyCatalog.TAN_VERTICAL, aspect);
        shader.safeGetUniform("SkyLight").set(light);
    }

    private static void uploadCatalog() {
        int oldBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        try {
            glBufferData(GL_ARRAY_BUFFER, catalog.vertices(), GL_STATIC_DRAW);
            int stride = ChaosSkyCatalog.STRIDE * Float.BYTES;
            glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(1, 2, GL_FLOAT, false, stride, 3L * Float.BYTES);
            glEnableVertexAttribArray(1);
            GTDishanhaiMod.LOGGER.info("Chaos terminal uploaded HYG catalog: {} stars ({} low tier)",
                    ChaosSkyCatalog.COUNT, catalog.lowCount());
        } finally {
            glBindBuffer(GL_ARRAY_BUFFER, oldBuffer);
        }
    }
}
