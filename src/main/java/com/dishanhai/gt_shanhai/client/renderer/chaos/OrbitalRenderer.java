// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Quality;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalEffectState.Layer.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;

/** Draws facility-local effects after terrain and opaque block entities have contributed depth. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class OrbitalRenderer {
    private static final AABB SITE_BOUNDS = new AABB(-174, -114, -174, 174, 114, 174);
    private static final float[] CORE_PIXEL_THRESHOLDS = {113, 57, 25, 9};
    private static final LinkedHashMap<BlockPos, Site> SITES = new LinkedHashMap<>(8, .75f, true);
    private static final Matrix4f POSE = new Matrix4f();
    private static ShaderInstance lightShader;
    private static long lastFrame;
    private static double frameMillis = 16;
    private static int bufferedFrames, adaptivePenalty;

    private OrbitalRenderer() {}

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        clear();
        lightShader = null;
        OrbitalRingMesh.shader(null);
        Util.backgroundExecutor().execute(OrbitalInstallationEffects::prepare);
        try (var ignored = StarLifterProfile.begin("Chaos.ResourceInitialization", false)) {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_light"), DefaultVertexFormat.POSITION_COLOR),
                    shader -> lightShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_ring"), DefaultVertexFormat.POSITION_TEX),
                    OrbitalRingMesh::shader);
            OrbitalUniverse.registerShaders(event);
            OrbitalKineticRenderer.register(event);
        } catch (IOException error) {
            GTDishanhaiMod.LOGGER.warn("Could not load Chaos Computation shaders", error);
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
            Minecraft game = Minecraft.getInstance();
            if (game.level == null) return;
            var receipts = OrbitalControllerBlockEntity.visibleIn(game.level);
            Quality quality = OrbitalClientConfig.quality();
            var mechanicalView = OrbitalClientConfig.mechanicalView();
            boolean debug = mechanicalView != OrbitalClientConfig.MechanicalView.NORMAL;
            boolean fields = OrbitalClientConfig.fields() && !debug;
            if (quality == Quality.OFF || receipts.isEmpty()) {
                if (!SITES.isEmpty()) clear();
                return;
            }
            if (quality == Quality.ADAPTIVE) updateBudget();
            var settings = UiPreferences.configured();
            boolean reduced = settings.reducedMotion();
            boolean startup = !reduced && OrbitalClientConfig.startupMotion();
            double tick = game.level.getGameTime() + (double) event.getPartialTick();
            double time = reduced ? 0 : tick / 20;
            int detailFloor = quality.detail + (quality == Quality.ADAPTIVE ? adaptivePenalty : 0);
            Vec3 eye = event.getCamera().getPosition();
            float projection = Math.abs(event.getProjectionMatrix().m11()) * game.getMainRenderTarget().viewHeight * .5f;
            ShaderInstance shader = lightShader == null ? GameRenderer.getPositionColorShader() : lightShader;
            boolean configured = false;
            boolean hdr = false;
            boolean trustedDepth = false;
            RenderState restore = null;
            var visible = new ArrayList<VisibleSite>(receipts.size());
            try {
                for (VisualState receipt : receipts) {
                    if (!receipt.formed() && !receipt.certifiedBefore()) continue;
                    Site instance;
                    View camera;
                    try (var ignored = StarLifterProfile.begin("Chaos.AnchorCulling", false)) {
                        instance = SITES.get(receipt.origin());
                        if (instance == null || instance.seed != receipt.seed()) {
                            if (instance != null) instance.close();
                            instance = new Site(receipt.origin(), receipt.seed());
                            instance.lastVisible = tick;
                            SITES.put(receipt.origin(), instance);
                        }
                        camera = new View(instance, eye, event.getFrustum(), projection, detailFloor);
                        if (camera.detail(SITE_BOUNDS, 416, 200) > 4) continue;
                    }
                    if (!configured) {
                        restore = new RenderState();
                        restore.apply();
                        configured = true;
                        trustedDepth = !Minecraft.useShaderTransparency() && OrbitalUniverse.trustedWorldDepth();
                    }
                    instance.lastVisible = tick;
                    instance.state.update(receipt, tick, startup);
                    Vec3 relative = instance.origin.subtract(eye);
                    instance.pose.set(event.getPoseStack().last().pose())
                            .translate((float) relative.x, (float) relative.y, (float) relative.z);
                    visible.add(new VisibleSite(instance, camera, receipt));
                    if (OrbitalClientConfig.kinetic()) {
                        instance.kinetic = OrbitalKineticRenderer.prepare(instance.kinetic, camera, receipt, tick, reduced);
                        OrbitalKineticRenderer.draw(instance.kinetic, instance.pose, false,
                                .65f + .35f * game.level.getSkyDarken(event.getPartialTick()), mechanicalView);
                    } else instance.kinetic = null;
                }
                if (configured && fields) {
                    restore.apply();
                    // Resolve each domain before the optional HDR pass for the installation.
                    visible.sort(java.util.Comparator.comparingDouble(entry -> -entry.site.origin.distanceToSqr(eye)));
                    for (var entry : visible) {
                        Site site = entry.site;
                        var bounds = OrbitalUniverse.modelBounds();
                        if (entry.view.detail(bounds, 430, 45) > 4) continue;
                        if (site.universe == null) try (var init = StarLifterProfile.begin("Chaos.Microcosm.Initialize", false)) {
                            site.universe = new OrbitalUniverse(entry.receipt.seed());
                        }
                        float load = Math.clamp(entry.receipt.load() / 100f, 0, 1);
                        site.universe.drawPocket(game.getMainRenderTarget(), site.pose, site.coreDetail(entry.view, bounds),
                                (float) (time % 18000), site.state.get(CORE), site.state.get(BOUNDARY),
                                site.state.get(ENERGY) * (.35f + .65f * load), entry.receipt.extractorMask(),
                                trustedDepth, OrbitalClientConfig.hdr() && OrbitalClientConfig.bloom());
                    }
                    if (trustedDepth && OrbitalClientConfig.hdr()) hdr = OrbitalHdr.begin(game.getMainRenderTarget());
                    else OrbitalHdr.close();
                }
                if (configured && !fields) OrbitalHdr.close();
                for (var entry : visible) {
                    if (!fields) break;
                    Site instance = entry.site;
                    View camera = entry.view;
                    VisualState receipt = entry.receipt;
                    POSE.set(instance.pose);
                    try (var ignored = StarLifterProfile.begin("Chaos.Composition", true)) {
                        float matter = instance.state.get(MATTER);
                        if (trustedDepth && matter > .015f) {
                            OrbitalCaptureVolume.draw(game.getMainRenderTarget(), POSE, camera, receipt, time, matter, false);
                        }
                        if (shader != null) OrbitalInstallationEffects.draw(POSE, shader, instance, camera, receipt, time);
                        if (OrbitalClientConfig.kinetic()) OrbitalKineticRenderer.draw(instance.kinetic, POSE, true, 1);
                    }
                }
                if (hdr) OrbitalHdr.composite(game.getMainRenderTarget(), OrbitalClientConfig.bloom());
            } finally {
                if (hdr) OrbitalHdr.restoreWorld(game.getMainRenderTarget());
                if (restore != null) restore.close();
            }
            var entries = SITES.values().iterator();
            while (entries.hasNext()) {
                Site instance = entries.next();
                if (tick - instance.lastVisible > 160) {
                    entries.remove();
                    instance.close();
                }
            }
        }

        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel().isClientSide()) Minecraft.getInstance().execute(OrbitalRenderer::clear);
        }
    }

    private static void updateBudget() {
        long now = System.nanoTime();
        double interval = (now - lastFrame) / 1_000_000d;
        lastFrame = now;
        if (interval < 1 || interval > 180) return;
        frameMillis += (interval - frameMillis) * .025;
        if (++bufferedFrames < 90) return;
        bufferedFrames = 0;
        if (frameMillis > 23 && adaptivePenalty < 2) adaptivePenalty++;
        if (frameMillis < 17.5 && adaptivePenalty > 0) adaptivePenalty--;
    }

    private static void clear() {
        try (var ignored = StarLifterProfile.begin("Chaos.ResourceRelease", false)) {
            SITES.values().forEach(Site::close);
            SITES.clear();
            OrbitalUniverse.clearShared();
            OrbitalRingMesh.close();
            OrbitalKineticRenderer.close();
        }
        lastFrame = 0;
        frameMillis = 16;
        bufferedFrames = 0;
        adaptivePenalty = 0;
    }

    private record VisibleSite(Site site, View view, VisualState receipt) {}

    static final class Site implements AutoCloseable {
        final long seed;
        final Vec3 origin;
        final OrbitalEffectState state = new OrbitalEffectState();
        final IdentityHashMap<AABB, AABB> worldBounds = new IdentityHashMap<>();
        OrbitalUniverse universe;
        final Matrix4f pose = new Matrix4f();
        final OrbitalAssemblyPose assemblyPose = OrbitalAssemblyPose.CONSTRUCTED;
        OrbitalKineticRenderer.Frame kinetic;
        private int coreLod;
        double lastVisible;

        Site(BlockPos origin, long seed) {
            this.origin = Vec3.atCenterOf(origin);
            this.seed = seed;
        }

        int coreDetail(View camera, AABB bounds) {
            double distance = camera.distance(bounds);
            double radius = bounds.getXsize() * .5;
            double radiusPixels = radius * camera.projection / (distance + radius);
            while (coreLod < CORE_PIXEL_THRESHOLDS.length && radiusPixels < CORE_PIXEL_THRESHOLDS[coreLod] * .9) coreLod++;
            while (coreLod > 0 && radiusPixels > CORE_PIXEL_THRESHOLDS[coreLod - 1] * 1.1) coreLod--;
            return Math.max(camera.floor, coreLod);
        }

        @Override public void close() { if (universe != null) universe.close(); }
    }

    record View(Site site, Vec3 eye, Frustum frustum, float projection, int floor) {
        double distance(AABB local) {
            double x = eye.x - site.origin.x, y = eye.y - site.origin.y, z = eye.z - site.origin.z;
            double dx = Math.max(0, Math.max(local.minX - x, x - local.maxX));
            double dy = Math.max(0, Math.max(local.minY - y, y - local.maxY));
            double dz = Math.max(0, Math.max(local.minZ - z, z - local.maxZ));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        int detail(AABB local, double limit, double extent) {
            double distance = distance(local);
            if (distance > limit || extent * projection < distance * .7) return 5;
            var world = site.worldBounds.get(local);
            if (world == null) {
                world = local.move(site.origin);
                site.worldBounds.put(local, world);
            }
            return frustum.isVisible(world) ? detailForProjection(distance, extent) : 5;
        }

        private int detailForProjection(double distance, double extent) {
            double pixels = extent * projection / Math.max(1, distance);
            int lod = pixels >= 64 ? 0 : pixels >= 32 ? 1 : pixels >= 15 ? 2 : pixels >= 6 ? 3 : 4;
            return Math.max(floor, lod);
        }
    }

    private record RenderState(boolean blend, boolean cull, boolean depthTest, boolean depthWrite, int depthFunc,
                               int src, int dst, int srcAlpha, int dstAlpha) implements AutoCloseable {
        RenderState() {
            this(glIsEnabled(GL_BLEND), glIsEnabled(GL_CULL_FACE), glIsEnabled(GL_DEPTH_TEST),
                    glGetBoolean(GL_DEPTH_WRITEMASK), glGetInteger(GL_DEPTH_FUNC),
                    glGetInteger(GL_BLEND_SRC_RGB), glGetInteger(GL_BLEND_DST_RGB),
                    glGetInteger(GL_BLEND_SRC_ALPHA), glGetInteger(GL_BLEND_DST_ALPHA));
        }

        void apply() {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(GL_LEQUAL);
        }

        @Override public void close() {
            RenderSystem.depthMask(depthWrite);
            RenderSystem.depthFunc(depthFunc);
            if (!depthTest) RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull();
            RenderSystem.blendFuncSeparate(src, dst, srcAlpha, dstAlpha);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }
}
