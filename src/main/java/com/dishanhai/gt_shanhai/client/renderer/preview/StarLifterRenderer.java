package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterBootTimeline;

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFx;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterWorld;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL33;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** 山海摘星者世界预览。内环绕水平轴翻转，外环沿 XZ 面自转。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StarLifterRenderer {
    private static final RenderType SURFACE = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
    private static final Quaternionf WORLD_ROTATION = new Quaternionf();
    private static final Vector3f RING_NORMAL = new Vector3f();
    private static final Vector3f EFFECT_CENTER = new Vector3f();
    private static final Matrix4f FALLBACK_POSE = new Matrix4f();
    private static final int ALL_RINGS = (1 << StarLifterGeometry.RINGS.size()) - 1;
    private static final HashMap<RadiusKey, StellarRadiusController> RADII = new HashMap<>();
    private static StellarRadiusController.Overrides debugOverrides = StellarRadiusController.Overrides.DEFAULT;
    private record RadiusKey(Vec3 center, long startTick) {}

    private record Preview(ClientLevel level, StarLifterInstallation installation) {}
    private record Effects(String name, Matrix4f pose, Quaternionf heading, Vec3 eye, double distanceSquared,
                           float cameraDepth, double ticks, boolean plasma, boolean clasp, int ringMask, long seed,
                           StarLifterEffects.Activity activity, StarLifterRig.Inlet inlet) {}
    private record RankedEffects(Effects effects, int rank) {}
    record WorldView(Vec3 eye, Frustum frustum, PoseStack pose, Matrix4f projection, double gameTick,
                     boolean afterShaderPack, float fogStart, float fogEnd, int fogShape, float[] fogColor) {
        WorldView(Vec3 eye, Frustum frustum, PoseStack pose, Matrix4f projection, double gameTick, boolean afterShaderPack) {
            // FogRenderer resets these before the deferred Oculus composite.
            this(eye, frustum, pose, projection, gameTick, afterShaderPack, RenderSystem.getShaderFogStart(),
                    RenderSystem.getShaderFogEnd(), RenderSystem.getShaderFogShape().getIndex(),
                    RenderSystem.getShaderFogColor().clone());
        }
    }
    private record DeferredFrame(ClientLevel level, List<StarLifterInstallation> installations, WorldView view,
                                 Matrix4f modelView, VertexSorting sorting) {}
    private record SurfaceMesh(VertexBuffer buffer, int vertices, double radius, double halfHeight) {}
    private record Buffers(SurfaceMesh star, VertexBuffer plasma, SurfaceMesh[] rings) implements AutoCloseable {
        @Override
        public void close() {
            star.buffer().close();
            plasma.close();
            for (SurfaceMesh ring : rings) ring.buffer().close();
        }
    }

    private static Preview preview;
    private static Buffers meshes;
    private static DeferredFrame deferred;
    private static ClientLevel budgetLevel;

    private StarLifterRenderer() {}

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        var spectrum = Commands.literal("spectrum").executes(ctx -> diagnostics(ctx.getSource()))
                .then(Commands.literal("reset").executes(ctx ->
                        previewRadius(ctx.getSource(), StellarRadiusController.Overrides.DEFAULT)))
                .then(Commands.argument("ratio", FloatArgumentType.floatArg(0, 1))
                        .then(Commands.argument("corona", FloatArgumentType.floatArg(.55f, 2.60f))
                                .then(Commands.argument("perturbation", FloatArgumentType.floatArg(0, 3))
                                        .executes(ctx -> previewRadius(ctx.getSource(), new StellarRadiusController.Overrides(
                                                FloatArgumentType.getFloat(ctx, "ratio"), FloatArgumentType.getFloat(ctx, "corona"),
                                                FloatArgumentType.getFloat(ctx, "perturbation")))))));
        event.getDispatcher().register(Commands.literal("shanhai").then(Commands.literal("star_lifter")
                .then(Commands.literal("show").then(Commands.argument("center", Vec3Argument.vec3())
                        .executes(ctx -> show(ctx.getSource(), Vec3Argument.getVec3(ctx, "center"),
                                StarLifterInstallation.DEFAULT_RADIUS, 0))
                        .then(Commands.argument("radius", FloatArgumentType.floatArg(
                                        StarLifterInstallation.MIN_RADIUS, StarLifterInstallation.MAX_RADIUS))
                                .executes(ctx -> show(ctx.getSource(), Vec3Argument.getVec3(ctx, "center"),
                                        FloatArgumentType.getFloat(ctx, "radius"), 0))
                                .then(Commands.argument("heading", FloatArgumentType.floatArg(-180.0f, 180.0f))
                                        .executes(ctx -> show(ctx.getSource(), Vec3Argument.getVec3(ctx, "center"),
                                                FloatArgumentType.getFloat(ctx, "radius"),
                                                FloatArgumentType.getFloat(ctx, "heading")))))))
                .then(Commands.literal("hide").executes(ctx -> {
                    preview = null;
                    ctx.getSource().sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.preview.hidden"), false);
                    return 1;
                }))
                .then(Commands.literal("fx").executes(ctx -> diagnostics(ctx.getSource())))
                .then(spectrum)
                .then(CoronaInspector.command())));
    }

    static StellarRadiusController.Overrides stellarDebugOverrides() { return debugOverrides; }

    private static int previewRadius(CommandSourceStack source, StellarRadiusController.Overrides overrides) {
        debugOverrides = overrides;
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.spectrum.preview",
                overrides.displayRatio(), overrides.coronaScale(), overrides.perturbationScale()), false);
        return 1;
    }

    private static int diagnostics(CommandSourceStack source) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null) return 0;
        var eye = client.gameRenderer.getMainCamera().getPosition();
        var nearest = StarLifterWorld.installations(level).stream()
                .min(java.util.Comparator.comparingDouble(installation -> installation.center().distanceToSqr(eye)));
        var installation = nearest.orElse(preview == null ? null : preview.installation());
        if (installation == null) {
            source.sendFailure(Component.translatable("gt_shanhai.star_lifter.fx.none"));
            return 0;
        }
        var state = installation.visual();
        long tick = level.getGameTime();
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.fx.status",
                installation.name(), state.stage(tick).name(),
                String.format(java.util.Locale.ROOT, "%.3f", state.ringSpeed(tick)),
                Math.round(100 * state.charge(tick)), StarLifterQualityBudget.diagnostics()), false);
        var controller = RADII.get(new RadiusKey(installation.center(), installation.startTick()));
        var size = controller == null ? StellarRadiusController.settled(state.spectrum(), state.engineeringTier(), tick)
                : controller.sample(state.spectrum(), state.engineeringTier(), tick);
        var visual = size.withDisplayScale(StarLifterGeometry.photosphereScale(state.reserveFraction(tick)));
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.spectrum.diagnostics",
                formatRadius(visual.photosphereRadius(), installation.radius()), formatRadius(visual.targetRadius(), installation.radius()),
                formatRadius(visual.maxSafeRadius(), installation.radius()), Math.round(visual.occupancy() * 100),
                formatRadius(visual.coronaRadius(), installation.radius()), formatRadius(visual.radiationRadius(), installation.radius()),
                Math.round(visual.transitionProgress() * 100)), false);
        return 1;
    }

    static String formatRadius(float normalized, float scale) {
        return String.format(Locale.ROOT, "%.2f", normalized * scale);
    }

    private static int show(CommandSourceStack source, Vec3 center, float radius, float heading) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return 0;
        preview = new Preview(level, new StarLifterInstallation("preview", center, radius, heading, level.getGameTime()));
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.preview.shown", radius, heading), false);
        return 1;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        preview = null;
        deferred = null;
        budgetLevel = null;
        RADII.clear();
        debugOverrides = StellarRadiusController.Overrides.DEFAULT;
        CoronaInspector.reset();
        StarLifterBlockModels.clearPendingSnapshots();
        StarLifterWorld.clearClient();
        StarLifterTerminalPreview.closeFrame();
        StarLifterProfile.finish();
        StarLifterQualityBudget.release();
        CoronaDepth.release();
        StarLifterRefraction.release();
        MillenniumRenderer.resetRain();
        MillenniumBloom.release();
        StarLifterMaterialRender.release();
    }

    @SubscribeEvent
    public static void onShutdown(GameShuttingDownEvent event) {
        StarLifterProfile.finish();
        StarLifterQualityBudget.release();
        release();
    }

    @SubscribeEvent
    public static void profileFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) StarLifterProfile.startFrame();
        else StarLifterProfile.endFrame();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            drawAfterShaderPack();
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        try (var profile = StarLifterProfile.begin("WorldSubmission", true)) {
            renderInstallations(event);
        }
    }

    private static void renderInstallations(RenderLevelStageEvent event) {
        deferred = null;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (budgetLevel != level) {
            StarLifterQualityBudget.release();
            StarLifterMaterialRender.release();
            MillenniumRenderer.resetRain();
            RADII.clear();
            budgetLevel = level;
        }
        var installations = StarLifterWorld.installations(level);
        if (preview != null) {
            if (preview.level() != level) {
                preview = null;
            } else {
                var shown = preview.installation();
                if (installations.stream().anyMatch(installation -> installation.center().equals(shown.center()))) {
                    preview = null;
                } else {
                    installations = new ArrayList<>(installations);
                    installations.add(shown);
                }
            }
        }
        if (installations.isEmpty()) {
            RADII.clear();
            if (MillenniumWorld.installations(level).isEmpty()) {
                MillenniumRenderer.resetRain();
                return;
            }
        }
        if (RADII.size() > installations.size()) {
            var current = new java.util.HashSet<RadiusKey>();
            for (var installation : installations) current.add(new RadiusKey(installation.center(), installation.startTick()));
            RADII.keySet().retainAll(current);
        }

        double gameTick = level.getGameTime() + (double) event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        if (BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial())) {
            // The shader pack replaces the main color target. Submit opaque surfaces and effects together after it.
            var pose = new PoseStack();
            pose.last().pose().set(event.getPoseStack().last().pose());
            pose.last().normal().set(event.getPoseStack().last().normal());
            var view = new WorldView(eye, event.getFrustum(), pose, new Matrix4f(event.getProjectionMatrix()), gameTick, true);
            deferred = new DeferredFrame(level, installations, view, new Matrix4f(RenderSystem.getModelViewMatrix()),
                    RenderSystem.getVertexSorting());
        } else {
            var view = new WorldView(eye, event.getFrustum(), event.getPoseStack(), event.getProjectionMatrix(), gameTick, false);
            drawInstallations(level, installations, view);
        }
    }

    private static void drawInstallations(ClientLevel level, List<StarLifterInstallation> installations, WorldView view) {
        // Both structures must write to the same depth target before the stellar effects pass.
        MillenniumRenderer.draw(view, MillenniumWorld.installations(level));
        if (installations.isEmpty()) return;
        List<Effects> visible = new ArrayList<>(installations.size());
        for (StarLifterInstallation installation : installations) {
            drawInstallation(view, level, installation, visible);
        }
        if (!visible.isEmpty()) drawEffects(visible, view.projection());
    }

    private static void drawInstallation(WorldView view, ClientLevel level,
                                         StarLifterInstallation installation, List<Effects> visible) {
        Vec3 relative = installation.center().subtract(view.eye());
        double distanceSquared = relative.lengthSqr();
        double drawDistance = Math.max(256.0, installation.radius() * 6.0);
        if (distanceSquared > drawDistance * drawDistance) return;
        var heading = Axis.YP.rotationDegrees(installation.heading());
        boolean originalMaterials = installation.usesOriginalMaterials();
        boolean clasp = installation.isController() && !originalMaterials && worldControlVisible(view.frustum(), installation, heading);
        if (!clasp && !view.frustum().isVisible(installation.bounds())) return;
        prepareMeshes();
        double gameTick = view.gameTick();
        double ticks = gameTick - installation.startTick();
        double ringTicks = installation.ringTicks(gameTick);
        var visual = installation.visual();
        var controller = RADII.computeIfAbsent(new RadiusKey(installation.center(), installation.startTick()), key -> new StellarRadiusController());
        boolean localPreview = preview != null && installation == preview.installation();
        var size = controller.sample(visual.spectrum(), visual.engineeringTier(), gameTick,
                localPreview ? debugOverrides : StellarRadiusController.Overrides.DEFAULT);
        var activity = StarLifterEffects.Activity.at(visual, gameTick, ringTicks, installation).withRadius(size);
        Vec3 eye = relative.scale(-1.0 / installation.radius());
        PoseStack pose = view.pose();
        pose.pushPose();
        try {
            pose.translate(relative.x, relative.y, relative.z);
            pose.scale(installation.radius(), installation.radius(), installation.radius());
            boolean plasma = plasmaEnabled();
            Vec3 center = installation.center();
            double extent = installation.radius() * (plasma ? StellarCoronaSystem.extent(activity.radius())
                    : activity.photosphereRadius() + activity.radius().radiusPerturbation());
            boolean starVisible = view.frustum().isVisible(bounds(center, extent, extent, extent));
            var materialMotion = originalMaterials ? StarLifterMaterialRender.Animation.STATIC
                    : StarLifterMaterialRender.animation(installation, installation.visual(), gameTick, ringTicks,
                    StarLifterMaterialRender.detail(Math.max(0, relative.length() - installation.radius())));
            int rings = drawStructure(view, level, installation, gameTick, ringTicks, heading, starVisible && !plasma,
                    clasp && installation.fixedMaterialsLoaded(level), activity, materialMotion);
            var target = Minecraft.getInstance().getMainRenderTarget();
            float diameter = (float) (target.viewHeight * Math.abs(view.projection().m11())
                    / Math.max(.1, eye.length()));
            float detail = Math.clamp((diameter - 30) / 120, 0, StarLifterVisual.WORLD_DETAIL.enabled() ? 4 : 1);
            var inlet = originalMaterials ? StarLifterRig.Inlet.BARE : StarLifterRig.draw(pose.last().pose(),
                    view.projection(), heading, activity, ticks, detail, rings, installation.radius(), materialMotion);
            if (plasma && starVisible || rings != 0 && StarLifterVisual.WORLD_COLLECTORS.enabled() || clasp) {
                var submittedPose = new Matrix4f(pose.last().pose());
                float depth = -RenderSystem.getModelViewMatrix().transformPosition(submittedPose.getTranslation(EFFECT_CENTER)).z;
                visible.add(new Effects(installation.name(), submittedPose, heading, eye, distanceSquared, depth,
                        ticks, plasma && starVisible, clasp, rings, center.hashCode(), activity, inlet));
            }
        } finally {
            pose.popPose();
        }
    }

    private static boolean worldControlVisible(Frustum frustum, StarLifterInstallation installation, Quaternionf heading) {
        var anchor = StarLifterStructure.controlAnchor();
        var world = heading.transform(RING_NORMAL.set((float) anchor.x, (float) anchor.y, (float) anchor.z))
                .mul(installation.radius());
        double extent = .31 * installation.radius();
        return frustum.isVisible(bounds(installation.center().add(world.x, world.y, world.z), extent, extent, extent));
    }

    private static void drawAfterShaderPack() {
        DeferredFrame frame = deferred;
        deferred = null;
        if (frame == null || frame.level() != Minecraft.getInstance().level) return;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        RenderSystem.backupProjectionMatrix();
        try (var profile = StarLifterProfile.begin("Composite", true)) {
            StarLifterProfile.framebuffer(profile);
            modelView.last().pose().set(frame.modelView());
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(frame.view().projection(), frame.sorting());
            // The final composite disables depth writes. Opaque meshes must occlude each other and the effects.
            withOpaqueDepth(() -> drawInstallations(frame.level(), frame.installations(), frame.view()));
        } finally {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    static void withOpaqueDepth(Runnable draw) {
        boolean depthWrite = GL33.glGetBoolean(GL33.GL_DEPTH_WRITEMASK);
        try {
            RenderSystem.depthMask(true);
            draw.run();
        } finally {
            RenderSystem.depthMask(depthWrite);
        }
    }

    private static void drawEffects(List<Effects> instances, Matrix4f projection) {
        boolean collectors = StarLifterVisual.WORLD_COLLECTORS.enabled();
        boolean detail = StarLifterVisual.WORLD_DETAIL.enabled();
        StarLifterQualityBudget.begin(System.nanoTime());
        StarLifterQualityBudget.startSubmission();
        try {
            var target = Minecraft.getInstance().getMainRenderTarget();
            if (instances.size() == 1) {
                drawEffects(instances.getFirst(), 0, target, projection, detail, collectors);
                return;
            }
            // Allocate detail and refraction by world distance. Blend by the depth of the projected center.
            instances.sort(Comparator.comparingDouble(Effects::distanceSquared));
            var drawOrder = new ArrayList<RankedEffects>(instances.size());
            for (int rank = 0; rank < instances.size(); rank++) {
                drawOrder.add(new RankedEffects(instances.get(rank), rank));
            }
            drawOrder.sort(Comparator.comparingDouble((RankedEffects entry) -> entry.effects().cameraDepth())
                    .thenComparingInt(RankedEffects::rank).reversed());
            for (var entry : drawOrder) {
                drawEffects(entry.effects(), entry.rank(), target, projection, detail, collectors);
            }
        } finally {
            StarLifterQualityBudget.endSubmission();
        }
    }

    private static void drawEffects(Effects effects, int rank, RenderTarget target, Matrix4f projection,
                                    boolean detail, boolean collectors) {
        double radiusDistance = effects.eye().length();
        double diameter = target.viewHeight * Math.abs(projection.m11()) / Math.max(.1, radiusDistance);
        float quality = StarLifterQualityBudget.detail(effects.name(), diameter, radiusDistance, rank, detail);
        var activity = effects.activity();
        if (effects.plasma()) {
            if (rank == 0 && quality > 1.35f && Minecraft.getInstance().screen == null
                    && StarLifterFx.REFRACTION.enabled() && StarLifterFx.CONTAINMENT.enabled()
                    && StarLifterQualityBudget.canRefract()) {
                float transientField = activity.wave() * (1 - activity.wave());
                float grade = Math.clamp((activity.engineeringTier() - 2) / 2, 0, 1);
                float strength = Math.clamp((quality - 1.35f) * .72f, 0, 1) * grade
                        * Math.max(activity.curvature(), transientField * .85f) * activity.reconstruction().fieldGain();
                StarLifterRefraction.draw(target, effects.pose(), projection, effects.heading(), activity, strength);
            }
            StarLifterEffects.drawPlasma(meshes.plasma(), effects.pose(), projection, effects.eye(),
                    effects.heading(), CoronaInspector.worldTick(effects.ticks()), activity, 1, quality, true, true,
                    ALL_RINGS, effects.seed());
        }
        StarLifterEffects.drawCollectors(effects.pose(), projection, effects.heading(), effects.ticks(), activity,
                quality, effects.ringMask(), effects.plasma(), effects.clasp(), collectors, effects.inlet());
    }

    private static boolean plasmaEnabled() {
        return StarLifterVisual.WORLD_STELLAR_EFFECT.enabled() && StarLifterEffects.hasPlasma();
    }

    static void drawTerminal(Matrix4f view, Matrix4f projection, StarLifterTerminalPreview.View scene, int hovered,
                             StarLifterStreams.Quality quality, VertexBuffer fixed, StarLifterProfile profile,
                             StarLifterEffects.Activity activity, ShaderInstance observation, StarLifterPreviewSamples samples, boolean certifiedWorkbenchRings) {
        prepareMeshes();
        boolean plasma = StarLifterEffects.hasPlasma();
        boolean originalMaterials = scene.visual().engineeringTier() == 1 && scene.materialTier() == 1;
        boolean starOnly = scene.starOnly(), wholeStructure = !starOnly && !scene.isolate();
        float bootMs = StarLifterBootTimeline.cueTime(scene.bootScan());
        float starLight = .06f + .94f * StarLifterBootTimeline.starLight(bootMs);
        int ringMask = starOnly ? 0 : wholeStructure ? ALL_RINGS : 1 << scene.ring();
        boolean initialized = bootMs >= StarLifterBootTimeline.HANDOFF;
        // A controller's server-certified four-ring structure stays real while idle, even if the
        // transient world-effects installation is absent. No structure proof means no rear geometry.
        boolean rearStudy = certifiedWorkbenchRings && starOnly && initialized && observation != null;
        boolean transparent = !starOnly && observation != null && initialized && scene.transparency() > 0;
        var materialMotion = originalMaterials ? StarLifterMaterialRender.Animation.STATIC
                : StarLifterMaterialRender.animation(scene.installation(), scene.visual(), scene.gameTick(),
                        scene.ringTicks(), quality == StarLifterStreams.Quality.FAR ? 1 : 4);
        var orientation = Axis.YP.rotationDegrees(scene.heading());
        if (plasma && transparent) drawTerminalPlasma(view, projection, scene, quality, activity, orientation, starLight, ringMask);
        SURFACE.setupRenderState();
        int previousSampler = -1;
        try {
            var shader = RenderSystem.getShader();
            if (!plasma) {
                RenderSystem.setShaderColor(starLight, starLight, starLight, 1);
                drawFallback(view, projection, shader, activity);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                StarLifterProfile.draw(profile, 1, meshes.star().vertices(), 0);
            }
            if (!starOnly || rearStudy) {
                if (observation != null) {
                    shader = observation;
                    previousSampler = samples.bindAtlas(RenderSystem.getShaderTexture(0));
                    observation.safeGetUniform("ObservationLight").set(scene.light());
                    observation.safeGetUniform("Engineering").set(scene.engineering());
                    observation.safeGetUniform("StructureTransparency").set(transparent ? scene.transparency() : 0);
                    observation.safeGetUniform("StudyBackDepth").set(rearStudy ? view.m32() - .24f : 0f);
                    observation.safeGetUniform("WorldSurface").set(0);
                    StarLifterEffects.illuminate(observation, activity);
                    StarLifterMaterialRender.apply(observation, originalMaterials ? null : scene.installation(),
                            scene.materialTier(), scene.visual(), scene.gameTick(), materialMotion);
                }
                var structure = new Matrix4f(view).rotate(orientation);
                if (transparent) {
                    // Resolve the closest shell against the photosphere, then composite it once at continuous opacity.
                    RenderSystem.colorMask(false, false, false, false);
                    observation.safeGetUniform("StructureDepthOnly").set(1);
                    try {
                        drawTerminalStructure(structure, projection, scene, hovered, fixed, profile, activity, shader,
                                observation, bootMs, false);
                    } finally {
                        observation.safeGetUniform("StructureDepthOnly").set(0);
                        RenderSystem.colorMask(true, true, true, true);
                    }
                    RenderSystem.depthFunc(GL33.GL_EQUAL);
                    RenderSystem.depthMask(false);
                }
                drawTerminalStructure(structure, projection, scene, hovered, fixed, profile, activity, shader,
                        observation, bootMs, transparent);
            }
        } finally {
            if (transparent) {
                RenderSystem.depthMask(true);
                RenderSystem.depthFunc(GL33.GL_LEQUAL);
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            }
            if (rearStudy) observation.safeGetUniform("StudyBackDepth").set(0f);
            if (previousSampler >= 0) GL33.glBindSampler(0, previousSampler);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
        var inlet = StarLifterRig.Inlet.BARE;
        if (initialized && !originalMaterials && !scene.separated() && !transparent) {
            inlet = StarLifterRig.draw(view, projection, orientation, activity, scene.ticks(), quality.ordinal(), ringMask,
                    scene.installation() == null ? StarLifterGeometry.DEFAULT_RADIUS : scene.installation().radius(),
                    materialMotion);
        }
        if (plasma && !transparent) drawTerminalPlasma(view, projection, scene, quality,
                initialized ? activity : activity.withoutOperations(), orientation, starLight, initialized ? ringMask : 0);
        // Keep the terminal's light contribution separate from the geometry coverage mask.
        RenderSystem.colorMask(true, true, true, false);
        if (!scene.separated()) {
            StarLifterEffects.drawCollectors(view, projection, orientation, scene.ticks(),
                    initialized ? activity : activity.withoutOperations(), quality.ordinal(), initialized ? ringMask : 0,
                    plasma && bootMs >= 2260, !originalMaterials && wholeStructure && initialized && !transparent,
                    !starOnly && initialized, inlet);
        }
    }

    private static void drawTerminalStructure(Matrix4f structure, Matrix4f projection, StarLifterTerminalPreview.View scene,
                                              int hovered, VertexBuffer fixed, StarLifterProfile profile,
                                              StarLifterEffects.Activity activity, ShaderInstance shader,
                                              ShaderInstance observation, float bootMs, boolean transparent) {
        int draws = 0, vertices = 0;
        int ring = scene.ring();
        float fixture = StarLifterBootTimeline.ringMaterial(bootMs, 0);
        if (!scene.isolate() && !scene.starOnly() && fixture > 0) {
            float shade = (1 - .45f * scene.stellar() - .18f * scene.transport()) * (1 - .18f * scene.selection());
            RenderSystem.setShaderColor(shade, shade, shade, 1);
            if (observation != null) {
                observation.safeGetUniform("RingSweep").set(1f);
                observation.safeGetUniform("MaterialSweep").set(fixture);
                observation.safeGetUniform("SelectionSweep").set(1f);
                StarLifterMaterialRender.surface(observation, -1);
                StarLifterEffects.occluders(observation, activity, null, -1);
            }
            drawTerminalSurface(fixed, structure, projection, shader, transparent);
            draws++;
        }
        for (int i = 0; i < meshes.rings().length; i++) {
            if (scene.isolate() && i != ring) continue;
            // The genuine inner/outer installed meshes supply only the far-side silhouette in a photosphere study.
            if (scene.starOnly() && i != 0 && i != StarLifterGeometry.OUTER_RING) continue;
            float sweep = StarLifterBootTimeline.ringSweep(bootMs, i);
            if (sweep <= 0) continue;
            if (observation != null) {
                observation.safeGetUniform("RingSweep").set(sweep);
                observation.safeGetUniform("MaterialSweep").set(StarLifterBootTimeline.ringMaterial(bootMs, i));
                observation.safeGetUniform("SelectionSweep").set(i == ring && scene.selection() > .01f ? scene.selectionSweep() : 1);
                StarLifterMaterialRender.surface(observation, i);
                StarLifterEffects.occluders(observation, activity, null, i);
            }
            float weight = i == ring ? scene.selection() : -scene.selection();
            float shade = (1 - .52f * scene.stellar() - .20f * scene.transport()) * (1 + .22f * weight);
            if (scene.starOnly()) shade = Math.max(.64f, shade);
            float highlight = i == hovered ? .20f : i == ring ? .12f * scene.selection() : 0;
            RenderSystem.setShaderColor(shade * (1 + highlight), shade * (1 + highlight * .5f), shade, 1);
            var mesh = meshes.rings()[i];
            var ringPose = new Matrix4f(structure).translate(scene.ringCenter(i, new Vector3f()))
                    .rotate(StarLifterGeometry.RINGS.get(i).orientation(scene.ringTicks()));
            drawTerminalSurface(mesh.buffer(), ringPose, projection, shader, transparent);
            draws++;
            vertices += mesh.vertices();
        }
        StarLifterProfile.draw(profile, draws, vertices, 0);
    }

    private static void drawTerminalSurface(VertexBuffer buffer, Matrix4f pose, Matrix4f projection,
                                            ShaderInstance shader, boolean transparent) {
        buffer.bind();
        if (!transparent) {
            buffer.drawWithShader(pose, projection, shader);
            return;
        }
        shader.setSampler("Sampler0", RenderSystem.getShaderTexture(0));
        shader.MODEL_VIEW_MATRIX.set(pose);
        shader.PROJECTION_MATRIX.set(projection);
        shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        shader.apply();
        try {
            // ShaderInstance applies its opaque blend state, so set premultiplied blending after binding it.
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL33.GL_ONE, GL33.GL_ONE_MINUS_SRC_ALPHA,
                    GL33.GL_ONE, GL33.GL_ONE_MINUS_SRC_ALPHA);
            buffer.draw();
        } finally {
            shader.clear();
        }
    }

    private static void drawTerminalPlasma(Matrix4f view, Matrix4f projection, StarLifterTerminalPreview.View scene,
                                           StarLifterStreams.Quality quality, StarLifterEffects.Activity activity,
                                           Quaternionf orientation, float light, int ringMask) {
        // Panning an orthographic view shifts the image without changing the sight direction.
        var eye = new Vec3(scene.perspective()
                ? view.originAffine(new Vector3f()) : view.positiveZ(new Vector3f()).mul(-view.m32()));
        long seed = scene.installation() == null ? 0 : scene.installation().center().hashCode();
        StarLifterEffects.drawPlasma(meshes.plasma(), view, projection, eye, orientation, scene.ticks(), activity,
                light, quality == StarLifterStreams.Quality.FAR ? 0 : 2, true, true, scene.separated() ? 0 : ringMask, seed);
    }

    private static int drawStructure(WorldView view, ClientLevel level, StarLifterInstallation installation,
                                     double gameTick, double ticks, Quaternionf heading, boolean drawStar, boolean fixedVisible,
                                     StarLifterEffects.Activity activity, StarLifterMaterialRender.Animation motion) {
        int rings = 0;
        PoseStack pose = view.pose();
        pose.pushPose();
        SURFACE.setupRenderState();
        int previousSampler = -1;
        try (var profile = StarLifterProfile.begin("DynamicRings", true)) {
            ShaderInstance shader = RenderSystem.getShader();
            if (shader == null) return 0;
            if (drawStar) {
                try (var star = StarLifterProfile.begin("StellarFallback", true)) {
                    drawFallback(pose.last().pose(), view.projection(), shader, activity);
                    StarLifterProfile.draw(star, 1, meshes.star().vertices(), 0);
                }
            }
            pose.mulPose(heading);
            ShaderInstance material = installation.usesOriginalMaterials() ? null : StarLifterTerminalPreview.materialShader();
            if (material != null) {
                shader = material;
                previousSampler = StarLifterMaterialRender.bindWorldAtlas(RenderSystem.getShaderTexture(0));
                StarLifterMaterialRender.apply(material, installation, 1, installation.visual(), gameTick, motion);
                StarLifterEffects.illuminate(material, activity);
                material.safeGetUniform("WorldSurface").set(1);
                material.safeGetUniform("ObservationLight").set(.46f - .022f * level.getSkyDarken());
            }
            for (int i = 0; i < meshes.rings().length; i++) {
                var mesh = meshes.rings()[i];
                var orientation = StarLifterGeometry.RINGS.get(i).orientation(ticks);
                if (!ringVisible(view.frustum(), installation, mesh, i, heading, orientation)) continue;
                rings |= 1 << i;
                pose.pushPose();
                try {
                    pose.mulPose(orientation);
                    if (material != null) {
                        StarLifterMaterialRender.surface(material, i);
                        StarLifterEffects.occluders(material, activity, null, i);
                    }
                    mesh.buffer().bind();
                    mesh.buffer().drawWithShader(pose.last().pose(), view.projection(), shader);
                    StarLifterProfile.draw(profile, 1, mesh.vertices(), 0);
                } finally {
                    pose.popPose();
                }
            }
            if (material != null && fixedVisible && installation.materials() != null
                    && motion.quality() > 0) {
                StarLifterMaterialRender.surface(material, -1);
                StarLifterEffects.occluders(material, activity, null, -1);
                material.safeGetUniform("WorldSurface").set(2);
                material.safeGetUniform("MaterialHeading").set(Math.round(installation.heading() / 90) & 3);
                var fixture = StarLifterTerminalPreview.fixedMesh();
                StarLifterMaterialRender.drawFixtures(fixture, material, pose.last().pose(), view.projection());
                StarLifterProfile.draw(profile, 1, 0, 0);
            }
        } finally {
            if (previousSampler >= 0) GL33.glBindSampler(0, previousSampler);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
            pose.popPose();
        }
        return rings;
    }

    private static void drawFallback(Matrix4f pose, Matrix4f projection, ShaderInstance shader,
                                     StarLifterEffects.Activity activity) {
        var color = RenderSystem.getShaderColor();
        float r = color[0], g = color[1], b = color[2], a = color[3];
        float spent = 1f - activity.reserveFraction();
        int spectral = activity.spectralColor();
        // Compensate for the blue-white T1 sprite while keeping its original baked UVs.
        RenderSystem.setShaderColor(r * (spectral >> 16) / 176f * (1f - .08f * spent),
                g * (spectral >> 8 & 255) / 209f * (1f - .34f * spent),
                b * (spectral & 255) / 255f * (1f - .06f * spent), a);
        try {
            var surface = meshes.star().buffer();
            surface.bind();
            surface.drawWithShader(FALLBACK_POSE.set(pose).scale(activity.stellarScale()), projection, shader);
        } finally {
            RenderSystem.setShaderColor(r, g, b, a);
        }
    }

    private static boolean ringVisible(Frustum frustum, StarLifterInstallation installation, SurfaceMesh mesh,
                                       int ring, Quaternionf heading, Quaternionf orientation) {
        WORLD_ROTATION.set(heading).mul(orientation).transform(RING_NORMAL.set(0, 1, 0));
        double radius = mesh.radius() * installation.radius();
        double height = Math.max(mesh.halfHeight(), .78 * StarLifterGeometry.RINGS.get(ring).height()) * installation.radius();
        return frustum.isVisible(bounds(installation.center(), extent(radius, height, RING_NORMAL.x),
                extent(radius, height, RING_NORMAL.y), extent(radius, height, RING_NORMAL.z)));
    }

    private static double extent(double radius, double height, float normal) {
        return radius * Math.sqrt(Math.max(0.0, 1.0 - (double) normal * normal)) + height * Math.abs(normal) + .01;
    }

    private static AABB bounds(Vec3 center, double x, double y, double z) {
        return new AABB(center.x - x, center.y - y, center.z - z, center.x + x, center.y + y, center.z + z);
    }

    // Borrow for this draw only: atlas reloads replace the meshes and logout releases the sprite table.
    static StarLifterLoadingRenderer.Assets loadingAssets() {
        prepareMeshes();
        int atlas = Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        var rings = new VertexBuffer[meshes.rings().length];
        for (int i = 0; i < rings.length; i++) rings[i] = meshes.rings()[i].buffer();
        return new StarLifterLoadingRenderer.Assets(atlas, StarLifterMaterialRender.spriteTexture(), meshes.plasma(), rings);
    }

    /** 展台先写入四环、采集器与光球的深度，日冕和采集流束才能被前方的结构遮挡。 */
    static void drawMiniature(Matrix4f model, Matrix4f projection, double ticks) {
        prepareMeshes();
        boolean external = BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial());
        boolean plasma = !external && plasmaEnabled();
        var material = external ? null : StarLifterTerminalPreview.materialShader();
        var activity = StarLifterMiniatureRenderer.stellarActivity(ticks);
        var eye = StarLifterMiniatureRenderer.localEye(model);
        float diameter = (float) (Minecraft.getInstance().getMainRenderTarget().viewHeight
                * Math.abs(projection.m11()) / Math.max(.1, eye.length()));
        int quality = StarLifterVisual.WORLD_DETAIL.enabled() ? StarLifterMaterialRender.detail(0) : 1;
        float detail = Math.clamp((diameter - 30) / 80, 0f, Math.min(2, quality));
        var motion = material == null ? StarLifterMaterialRender.Animation.STATIC
                : StarLifterMaterialRender.animation(null, StarLifterMiniatureRenderer.EXHIBIT,
                        ticks, ticks, diameter < 40 ? 1 : quality);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL33.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        drawMiniatureRings(model, projection, activity, material, motion, !plasma);
        if (external) return;

        var heading = new Quaternionf();
        var inlet = material == null ? StarLifterRig.Inlet.BARE
                : StarLifterRig.draw(model, projection, heading, activity, ticks, detail, ALL_RINGS,
                        StarLifterGeometry.DEFAULT_RADIUS, motion);
        if (plasma) {
            // The corona samples a clipped copy of scene depth. Skip the volume on targets
            // without depth, and when it would cover only a few pixels.
            boolean corona = diameter >= 16 && CoronaDepth.available();
            StarLifterEffects.drawPlasma(meshes.plasma(), model, projection, eye, heading, ticks,
                    activity, .72f, detail, true, corona, ALL_RINGS, 0L);
        }
        StarLifterEffects.drawCollectors(model, projection, heading, ticks, activity, detail, ALL_RINGS,
                plasma, false, StarLifterVisual.WORLD_COLLECTORS.enabled(), inlet);
    }

    private static void drawMiniatureRings(Matrix4f model, Matrix4f projection, StarLifterEffects.Activity activity,
                                           ShaderInstance material, StarLifterMaterialRender.Animation motion,
                                           boolean fallbackStar) {
        var color = RenderSystem.getShaderColor();
        float r = color[0], g = color[1], b = color[2], a = color[3];
        int previousSampler = -1;
        SURFACE.setupRenderState();
        try {
            var shader = RenderSystem.getShader();
            if (shader == null) return;
            previousSampler = StarLifterMaterialRender.bindWorldAtlas(RenderSystem.getShaderTexture(0));
            double ticks = activity.ringTicks();
            if (material != null) {
                RenderSystem.setShaderColor(1, 1, 1, 1);
                material.setSampler("MaterialCells", null);
                StarLifterMaterialRender.apply(material, null, 1, StarLifterMiniatureRenderer.EXHIBIT, ticks, motion);
                StarLifterEffects.illuminate(material, activity);
                material.safeGetUniform("WorldSurface").set(1);
                material.safeGetUniform("ObservationLight").set(.60f);
            } else {
                RenderSystem.setShaderColor(1.65f, 1.7f, 1.8f, 1);
            }
            var ring = new Matrix4f();
            var rotation = new Quaternionf();
            for (int i = 0; i < meshes.rings().length; i++) {
                ring.set(model).rotate(StarLifterGeometry.RINGS.get(i).orientation(ticks, rotation));
                if (material != null) {
                    StarLifterMaterialRender.surface(material, i);
                    StarLifterEffects.occluders(material, activity, null, i);
                }
                meshes.rings()[i].buffer().bind();
                meshes.rings()[i].buffer().drawWithShader(ring, projection, material == null ? shader : material);
            }
            if (fallbackStar) {
                RenderSystem.setShaderColor(1.12f, 1.15f, 1.18f, 1);
                meshes.star().buffer().bind();
                meshes.star().buffer().drawWithShader(model, projection, shader);
            }
        } finally {
            if (previousSampler >= 0) GL33.glBindSampler(0, previousSampler);
            RenderSystem.setShaderColor(r, g, b, a);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    private static void prepareMeshes() {
        if (meshes != null) return;
        try (var profile = StarLifterProfile.begin("ResourceUpdate", true)) {
            meshes = bake();
            int vertices = meshes.star().vertices();
            for (var ring : meshes.rings()) vertices += ring.vertices();
            StarLifterProfile.draw(profile, 0, 0, vertices * DefaultVertexFormat.NEW_ENTITY.getVertexSize()
                    + meshes.star().vertices() * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize());
        }
    }

    private static Buffers bake() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var surfaces = StarLifterGeometry.Surface.values();
        var sprites = new TextureAtlasSprite[surfaces.length];
        for (var surface : surfaces) {
            var id = new ResourceLocation(GTDishanhaiMod.MOD_ID,
                    "block/star_lifter/" + surface.name().toLowerCase(Locale.ROOT));
            sprites[surface.ordinal()] = atlas.apply(id);
        }
        SurfaceMesh[] rings = new SurfaceMesh[StarLifterGeometry.RINGS.size()];
        SurfaceMesh star = bakeMesh(StarLifterGeometry::star, sprites, false);
        VertexBuffer plasma = null;
        try {
            plasma = StarLifterEffects.bakeSurface();
            for (int i = 0; i < rings.length; i++) {
                int ring = i;
                rings[i] = bakeMesh(mesh -> StarLifterGeometry.ring(ring, mesh), sprites, true);
            }
            return new Buffers(star, plasma, rings);
        } catch (RuntimeException exception) {
            star.buffer().close();
            if (plasma != null) plasma.close();
            for (SurfaceMesh ring : rings) if (ring != null) ring.buffer().close();
            throw exception;
        }
    }

    private static SurfaceMesh bakeMesh(Consumer<StarLifterGeometry.Mesh> geometry,
                                         TextureAtlasSprite[] sprites, boolean ring) {
        var bounds = new MeshBounds();
        var buffer = uploadMesh(DefaultVertexFormat.NEW_ENTITY, builder -> geometry.accept((surface, a, b, c, d) -> {
            bounds.include(a);
            bounds.include(b);
            bounds.include(c);
            bounds.include(d);
            TextureAtlasSprite sprite = sprites[surface.ordinal()];
            Vec3 side = new Vec3(b.x() - a.x(), b.y() - a.y(), b.z() - a.z());
            Vec3 diagonal = new Vec3(c.x() - a.x(), c.y() - a.y(), c.z() - a.z());
            Vec3 normal = side.cross(diagonal).normalize();
            int tone = surface == StarLifterGeometry.Surface.STELLAR ? 255
                    : (int) (213 + 34 * Math.max(0.0, normal.y()));
            double arcRadius = .5 * (Math.hypot(a.x(), a.z()) + Math.hypot(c.x(), c.z()));
            int light = ring ? ringMetricLight(arcRadius) : LightTexture.FULL_BRIGHT;
            vertex(builder, a, sprite.getU0(), sprite.getV1(), normal, tone, surface.ordinal(), light);
            vertex(builder, b, sprite.getU1(), sprite.getV1(), normal, tone, surface.ordinal(), light);
            vertex(builder, c, sprite.getU1(), sprite.getV0(), normal, tone, surface.ordinal(), light);
            vertex(builder, d, sprite.getU0(), sprite.getV0(), normal, tone, surface.ordinal(), light);
        }));
        return new SurfaceMesh(buffer, bounds.vertices, Math.sqrt(bounds.radiusSquared), bounds.halfHeight);
    }

    private static final class MeshBounds {
        private int vertices;
        private double radiusSquared, halfHeight;

        private void include(StarLifterGeometry.Point point) {
            vertices++;
            radiusSquared = Math.max(radiusSquared, point.x() * point.x() + point.z() * point.z());
            halfHeight = Math.max(halfHeight, Math.abs(point.y()));
        }
    }

    static VertexBuffer uploadMesh(VertexFormat format, Consumer<BufferBuilder> emit) {
        return StarLifterMeshUpload.upload(format, emit);
    }

    static void vertex(BufferBuilder builder, StarLifterGeometry.Point position,
                               float u, float v, Vec3 normal, int tone) {
        vertex(builder, position, u, v, normal, tone, 0, LightTexture.FULL_BRIGHT);
    }

    // entity_solid divides the light coordinates by 16 before its lightmap lookup.
    static int ringMetricLight(double radius) {
        int encoded = (int) Math.round(radius * 160);
        return LightTexture.FULL_BRIGHT | (encoded & 15) | (encoded >> 4) << 16;
    }

    private static void vertex(BufferBuilder builder, StarLifterGeometry.Point position,
                               float u, float v, Vec3 normal, int tone, int surface, int light) {
        builder.vertex(position.x(), position.y(), position.z()).color(tone, tone - surface, tone, 255)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Resources {
        private Resources() {}

        @SubscribeEvent
        public static void registerShader(RegisterShadersEvent event) {
            MillenniumRenderer.register(event);
            StarLifterEffects.registerShader(event);
            StarLifterRefraction.register(event);
            StarLifterStreams.register(event);
            StarLifterRig.register(event);
            StarLifterTerminalPreview.register(event);
            StellarSceneGlass.register(event);
        }

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                if (RenderSystem.isOnRenderThread()) {
                    reloadMeshes();
                } else {
                    RenderSystem.recordRenderCall(StarLifterRenderer::reloadMeshes);
                }
            });
        }
    }

    private static void reloadMeshes() {
        release();
        // The block atlas has been applied. Upload immutable geometry under the reload screen,
        // not on the first visible frame or when adaptive detail picks a new tier.
        prepareMeshes();
        StarLifterEffects.prepareCorona();
        StarLifterStreams.prepareMeshes();
        StarLifterRig.prepare();
    }

    private static void release() {
        MillenniumRenderer.release();
        StarLifterMaterialRender.release();
        StarLifterTerminalPreview.release();
        StarLifterStreams.release();
        StarLifterRig.release();
        StarLifterEffects.release();
        StarLifterRefraction.release();
        if (meshes != null) {
            meshes.close();
            meshes = null;
        }
    }
}
