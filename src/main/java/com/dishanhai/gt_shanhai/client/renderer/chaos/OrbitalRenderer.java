// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Quality;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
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
    private static final AdaptiveBudget ADAPTIVE = new AdaptiveBudget();

    private OrbitalRenderer() {}

    @SubscribeEvent
    public static void kineticAssets(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(OrbitalKineticRenderer.RELOAD);
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        SITES.values().forEach(Site::close);
        releaseSharedResources();
        // Forge owns the shader objects. Drop every previous reference before any registration can fail.
        lightShader = null;
        OrbitalRingMesh.shader(null);
        OrbitalUniverse.resetShaders();
        OrbitalKineticRenderer.resetShader();
        OrbitalCoreHologram.register(event);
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

    /** A dimension key and block position can both survive a change of client world. */
    static final class WorldResources<L> {
        private final java.util.function.Consumer<L> release;
        private L owner;

        WorldResources(Runnable release) { this(ignored -> release.run()); }
        WorldResources(java.util.function.Consumer<L> release) { this.release = release; }

        boolean owns(L level) { return level != null && owner == level; }

        void enter(L level) {
            if (owner == level) return;
            if (owner != null) {
                L previous = owner;
                owner = null;
                release.accept(previous);
            }
            owner = level;
        }

        void unload(L level) {
            if (owner == level) enter(null);
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        private record DeferredFrame(ClientLevel level, Collection<VisualState> receipts, Quality quality,
                                     Vec3 eye, Matrix4f pose, Matrix4f projection, Frustum frustum,
                                     float partialTick, VertexSorting sorting) {}

        private static DeferredFrame deferred;
        private static final WorldResources<ClientLevel> RESOURCES = new WorldResources<>(OrbitalRenderer::clear);

        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                drawAfterShaderPack();
                return;
            }
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
            deferred = null;
            Minecraft game = Minecraft.getInstance();
            if (game.level == null) {
                RESOURCES.enter(null);
                return;
            }
            var receipts = OrbitalControllerBlockEntity.visibleIn(game.level);
            Quality quality = OrbitalClientConfig.quality();
            if (quality == Quality.OFF || receipts.isEmpty()) {
                RESOURCES.enter(null);
                return;
            }
            RESOURCES.enter(game.level);
            Vec3 eye = event.getCamera().getPosition();
            Matrix4f pose = event.getPoseStack().last().pose();
            Matrix4f projection = event.getProjectionMatrix();
            Frustum frustum = event.getFrustum();
            float partialTick = event.getPartialTick();
            // The shader pack's final pass overwrites the main color target. Keep the
            // early stage's camera matrices and draw once after that pass has finished.
            if (BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) {
                deferred = new DeferredFrame(game.level, receipts, quality, eye, new Matrix4f(pose),
                        new Matrix4f(projection), frustum, partialTick, RenderSystem.getVertexSorting());
                return;
            }
            draw(game, receipts, quality, eye, pose, projection, frustum, partialTick,
                    !Minecraft.useShaderTransparency() && !BlackHoleIris.reflectionBroken());
        }

        private static void drawAfterShaderPack() {
            DeferredFrame frame = deferred;
            deferred = null;
            if (frame == null) return;
            Minecraft game = Minecraft.getInstance();
            if (frame.level() != game.level) return;
            game.getMainRenderTarget().bindWrite(false);
            RenderSystem.backupProjectionMatrix();
            try (var ignored = StarLifterProfile.begin("Chaos.AfterShaderPackComposite", true)) {
                RenderSystem.setProjectionMatrix(frame.projection(), frame.sorting());
                draw(game, frame.receipts(), frame.quality(), frame.eye(), frame.pose(), frame.projection(),
                        frame.frustum(), frame.partialTick(), false);
            } finally {
                RenderSystem.restoreProjectionMatrix();
            }
        }

        private static void draw(Minecraft game, Collection<VisualState> receipts, Quality quality, Vec3 eye,
                                 Matrix4f pose, Matrix4f projectionMatrix, Frustum frustum, float partialTick,
                                 boolean trustedDepth) {
            var mechanicalView = OrbitalClientConfig.mechanicalView();
            boolean debug = mechanicalView != OrbitalClientConfig.MechanicalView.NORMAL;
            boolean fields = OrbitalClientConfig.fields() && !debug;
            var settings = UiPreferences.configured();
            boolean reduced = settings.reducedMotion();
            boolean startup = !reduced && OrbitalClientConfig.startupMotion();
            double tick = game.level.getGameTime() + (double) partialTick;
            int pressure = ADAPTIVE.pressure();
            var budget = OrbitalClientConfig.budget(quality, pressure);
            boolean hdrRequested = budget.enhancedPostProcessing() && OrbitalClientConfig.hdr();
            boolean bloom = budget.enhancedPostProcessing() && OrbitalClientConfig.bloom();
            float projection = Math.abs(projectionMatrix.m11()) * game.getMainRenderTarget().viewHeight * .5f;
            float daylight = .65f + .35f * game.level.getSkyDarken(partialTick);
            ShaderInstance shader = lightShader == null ? GameRenderer.getPositionColorShader() : lightShader;
            boolean configured = false;
            boolean hdr = false;
            boolean frameDrawn = false;
            RenderState restore = null;
            var visible = new ArrayList<VisibleSite>(receipts.size());
            int detailSites = 0;
            boolean kinetic = OrbitalClientConfig.kinetic();
            if (kinetic) OrbitalKineticRenderer.beginFrame();
            try {
                for (VisualState receipt : receipts) {
                    if (!receipt.formed() && !receipt.certifiedBefore()) continue;
                    Site instance;
                    View camera;
                    try (var ignored = StarLifterProfile.begin("Chaos.AnchorCulling", false)) {
                        instance = SITES.get(receipt.origin());
                        if (instance == null || instance.seed != receipt.seed() || instance.orientation != receipt.orientation()) {
                            if (instance != null) instance.close();
                            instance = new Site(receipt.origin(), receipt.seed(), receipt.orientation());
                            instance.lastVisible = tick;
                            SITES.put(receipt.origin(), instance);
                        }
                        camera = new View(instance, eye, frustum, projection,
                                budget.geometryDetail(), budget.visibleDistance(), budget.lodBias());
                        if (camera.detail(SITE_BOUNDS, 416, 200) > 4) continue;
                    }
                    if (!configured) {
                        restore = new RenderState();
                        restore.apply();
                        configured = true;
                        if (!trustedDepth && !OrbitalUniverse.beginFinalDepth(game.getMainRenderTarget(),
                                OrbitalKineticRenderer.shader(), lightShader, OrbitalRingMesh.shader())) return;
                    }
                    instance.lastVisible = tick;
                    instance.state.update(receipt, tick, startup, reduced);
                    Vec3 relative = instance.origin.subtract(eye);
                    instance.pose.set(pose)
                            .translate((float) relative.x, (float) relative.y, (float) relative.z)
                            .rotateY(instance.orientation.modelYaw());
                    int pocketLod = -1;
                    if (fields && camera.detail(OrbitalUniverse.modelBounds(), 430, 45) <= 4) {
                        pocketLod = instance.projectedCoreDetail(camera, OrbitalUniverse.modelBounds());
                    }
                    boolean wantsDetail = pocketLod >= 0 && Math.max(pocketLod, budget.universeDetail()) < 4
                            && instance.state.get(CORE) > .001f && instance.universe != null && instance.universe.catalogueReady();
                    if (wantsDetail) detailSites++;
                    visible.add(new VisibleSite(instance, camera, receipt, pocketLod, wantsDetail));
                    if (kinetic) {
                        instance.kinetic = OrbitalKineticRenderer.prepare(instance.kinetic, camera, receipt, tick, reduced, budget);
                        OrbitalKineticRenderer.draw(instance.kinetic, instance.pose, false, daylight, mechanicalView);
                    } else instance.kinetic = null;
                }
                if (configured && fields) {
                    restore.apply();
                    // Resolve each domain before the optional HDR pass for the installation.
                    visible.sort(java.util.Comparator.comparingDouble(entry -> -entry.site.origin.distanceToSqr(eye)));
                    int detailSlots = OrbitalCelestialSelection.frameLimit(budget.universeDetail(),
                            budget.volume() == OrbitalClientConfig.VolumeQuality.ULTRA);
                    int rank = detailSites;
                    for (var entry : visible) {
                        if (entry.pocketLod < 0) continue;
                        int share = entry.wantsDetail ? OrbitalCelestialSelection.siteShare(detailSlots, --rank, detailSites) : 0;
                        Site site = entry.site;
                        if (site.universe == null) try (var init = StarLifterProfile.begin("Chaos.Microcosm.Initialize", false)) {
                            site.universe = new OrbitalUniverse(entry.receipt.seed());
                        }
                        float load = site.state.load();
                        double time = site.state.seconds(reduced);
                        site.universe.drawPocket(game.getMainRenderTarget(), site.pose, entry.pocketLod,
                                (float) (time % 18000), site.state.get(CORE), site.state.get(BOUNDARY),
                                site.state.get(ENERGY) * (.35f + .65f * load), entry.receipt.extractorWorkingMask(),
                                trustedDepth, bloom, budget, share);
                    }
                    if (trustedDepth && hdrRequested) hdr = OrbitalHdr.begin(game.getMainRenderTarget());
                    else OrbitalHdr.close();
                }
                if (configured && !fields) OrbitalHdr.close();
                for (var entry : visible) {
                    if (!fields) break;
                    Site instance = entry.site;
                    View camera = entry.view;
                    VisualState receipt = entry.receipt;
                    double time = instance.state.seconds(reduced);
                    POSE.set(instance.pose);
                    try (var ignored = StarLifterProfile.begin("Chaos.Composition", true)) {
                        float matter = instance.state.get(MATTER);
                        if (trustedDepth && matter > .015f) {
                            OrbitalCaptureVolume.draw(game.getMainRenderTarget(), POSE,
                                    camera.withFloor(budget.volume().detail), receipt, time, matter, false);
                        }
                        if (shader != null) {
                            instance.controllerFront = OrbitalComputationSignals.front(game.level, camera, receipt);
                            OrbitalInstallationEffects.draw(POSE, shader, instance,
                                    camera.withFloor(budget.flowDetail()), receipt, time, budget);
                        }
                        if (kinetic) OrbitalKineticRenderer.draw(instance.kinetic, POSE, true, daylight);
                    }
                }
                if (hdr) OrbitalHdr.composite(game.getMainRenderTarget(), bloom);
                // The local documentary projection is always LDR, with the world's ordinary depth.
                if (configured && trustedDepth && !debug && OrbitalClientConfig.coreHologram()) {
                    restore.apply();
                    // The shader state cache can retain this material between draws; establish the LDR blend explicitly.
                    RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                            GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
                    for (var entry : visible) OrbitalCoreHologram.draw(game.level, entry.site(), entry.view(),
                            entry.receipt(), reduced, budget.geometryDetail() >= 3);
                }
                frameDrawn = configured;
            } finally {
                if (!trustedDepth && configured) OrbitalUniverse.endFinalDepth();
                if (hdr) OrbitalHdr.restoreWorld(game.getMainRenderTarget());
                if (restore != null) restore.close();
                maintainSites(SITES.values(), ADAPTIVE, tick, quality == Quality.ADAPTIVE && frameDrawn, System.nanoTime());
            }
        }

        // Even a rejected final-depth frame ages out resources, but it must not become a slow-frame sample.
        static void maintainSites(Collection<Site> sites, AdaptiveBudget budget, double tick, boolean sample, long now) {
            if (sample) {
                int previous = budget.pressure();
                budget.sample(now);
                if (budget.pressure() != previous) StarLifterProfile.mark("Chaos.AdaptiveBudget." + budget.pressure());
            } else budget.suspend();
            var entries = sites.iterator();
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
            if (event.getLevel() instanceof ClientLevel level) {
                Minecraft.getInstance().execute(() -> RESOURCES.unload(level));
            }
        }
    }

    static final class AdaptiveBudget {
        private long lastFrame;
        private double frameMillis = 16;
        private int bufferedFrames;
        private int pressure;

        int pressure() { return pressure; }

        void sample(long now) {
            double interval = (now - lastFrame) / 1_000_000d;
            boolean first = lastFrame == 0;
            lastFrame = now;
            if (first || interval < 1 || interval > 180) return;
            frameMillis += (interval - frameMillis) * .025;
            if (++bufferedFrames < 90) return;
            bufferedFrames = 0;
            if (frameMillis > 23 && pressure < OrbitalClientConfig.MAX_ADAPTIVE_PRESSURE) pressure++;
            if (frameMillis < 17.5 && pressure > 0) pressure--;
        }

        void suspend() {
            lastFrame = 0;
            bufferedFrames = 0;
        }

        void reset() {
            suspend();
            frameMillis = 16;
            pressure = 0;
        }
    }

    private static void clear() {
        try (var ignored = StarLifterProfile.begin("Chaos.ResourceRelease", false)) {
            SITES.values().forEach(Site::close);
            SITES.clear();
            releaseSharedResources();
        }
        ADAPTIVE.reset();
    }

    private static void releaseSharedResources() {
        World.deferred = null;
        OrbitalUniverse.clearShared();
        OrbitalRingMesh.close();
        OrbitalKineticRenderer.close();
        OrbitalCoreHologram.close();
    }

    private record VisibleSite(Site site, View view, VisualState receipt, int pocketLod, boolean wantsDetail) {}

    static final class Site implements AutoCloseable {
        final long seed;
        final Vec3 origin;
        final OrbitalOrientation orientation;
        final OrbitalEffectState state = new OrbitalEffectState();
        final OrbitalCoreHologram.Fixture coreHologram = new OrbitalCoreHologram.Fixture();
        final IdentityHashMap<AABB, AABB> worldBounds = new IdentityHashMap<>();
        OrbitalUniverse universe;
        final Matrix4f pose = new Matrix4f();
        final OrbitalAssemblyPose assemblyPose = OrbitalAssemblyPose.CONSTRUCTED;
        OrbitalKineticRenderer.Frame kinetic;
        Direction controllerFront;
        private int coreLod;
        double lastVisible;

        Site(BlockPos origin, long seed) { this(origin, seed, OrbitalOrientation.NORTH); }

        Site(BlockPos origin, long seed, OrbitalOrientation orientation) {
            this.orientation = orientation;
            this.origin = Vec3.atCenterOf(origin);
            this.seed = seed;
        }

        Vec3 local(Vec3 world) {
            return orientation.inverse().rotate(world.subtract(origin));
        }

        int projectedCoreDetail(View camera, AABB bounds) {
            double distance = camera.distance(bounds);
            double radius = bounds.getXsize() * .5;
            double radiusPixels = radius * camera.detailProjection() / (distance + radius);
            while (coreLod < CORE_PIXEL_THRESHOLDS.length && radiusPixels < CORE_PIXEL_THRESHOLDS[coreLod] * .9) coreLod++;
            while (coreLod > 0 && radiusPixels > CORE_PIXEL_THRESHOLDS[coreLod - 1] * 1.1) coreLod--;
            return coreLod;
        }

        @Override public void close() {
            if (universe != null) universe.close();
            universe = null;
            kinetic = null;
            worldBounds.clear();
        }
    }

    record View(Site site, Vec3 eye, Frustum frustum, float projection, int floor, int visibleDistance, int lodBias,
                Vec3 localEye) {
        View(Site site, Vec3 eye, Frustum frustum, float projection, int floor, int visibleDistance, int lodBias) {
            this(site, eye, frustum, projection, floor, visibleDistance, lodBias, site.local(eye));
        }

        View(Site site, Vec3 eye, Frustum frustum, float projection, int floor) {
            this(site, eye, frustum, projection, floor, Integer.MAX_VALUE, 0);
        }

        View(Site site, Vec3 eye, Frustum frustum, float projection, int floor, int visibleDistance) {
            this(site, eye, frustum, projection, floor, visibleDistance, 0);
        }

        View withFloor(int detail) {
            return detail == floor ? this : new View(site, eye, frustum, projection, detail, visibleDistance, lodBias, localEye);
        }

        double distance(AABB local) {
            double x = localEye.x, y = localEye.y, z = localEye.z;
            double dx = Math.max(0, Math.max(local.minX - x, x - local.maxX));
            double dy = Math.max(0, Math.max(local.minY - y, y - local.maxY));
            double dz = Math.max(0, Math.max(local.minZ - z, z - local.maxZ));
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        int detail(AABB local, double limit, double extent) {
            return detail(local, limit, extent, floor);
        }

        int detail(AABB local, double limit, double extent, int minimum) {
            double distance = distance(local);
            if (distance > Math.min(limit, visibleDistance) || extent * projection < distance * .7) return 5;
            var world = site.worldBounds.get(local);
            if (world == null) {
                world = new AABB(site.orientation.rotate(new Vec3(local.minX, local.minY, local.minZ)),
                        site.orientation.rotate(new Vec3(local.maxX, local.maxY, local.maxZ))).move(site.origin);
                site.worldBounds.put(local, world);
            }
            return frustum.isVisible(world) ? detailForProjection(distance, extent, minimum) : 5;
        }

        private int detailForProjection(double distance, double extent, int minimum) {
            double pixels = extent * detailProjection() / Math.max(1, distance);
            int lod = pixels >= 64 ? 0 : pixels >= 32 ? 1 : pixels >= 15 ? 2 : pixels >= 6 ? 3 : 4;
            return Math.max(minimum, lod);
        }

        float detailProjection() {
            // Bias only detail thresholds. Frustum and subpixel culling retain actual projection.
            return Math.scalb(projection, -lodBias);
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
