package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxDraw;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFx;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

/** 摘星者的星面、日珥、日冕与采集流，所有坐标以预览基准半径为单位。 */
final class StarLifterEffects {
    private static final double TAU = Math.PI * 2.0;
    static final int PLASMA_PERIOD = 1040;
    private record Plasma(ShaderInstance shader, AbstractUniform phase, AbstractUniform eye,
                          AbstractUniform activity, AbstractUniform collectorFrame, AbstractUniform stellarScale,
                          AbstractUniform reserveFraction, AbstractUniform observationExposure, AbstractUniform field) {}

    record Activity(float ignition, float load, float fault, float resonance, float reserveFraction,
                    double ringTicks, float energy, float progress, float recovery, float engineeringTier,
                    float scan, float curvature, float wave, int waveNode, double wavePhase, int nodeFaults, float standby,
                    long nodeAnchor, float nodeBlend, int spectrum, StarLifterMaterialRender.Reconstruction reconstruction,
                    StellarRadiusController.Snapshot radiusState, StellarSpectrum.Profile interpolatedSpectrum) {
        Activity(float ignition, float load, float fault, float resonance, float reserveFraction, double ringTicks,
                 float energy, float progress, float recovery, float engineeringTier, float scan, float curvature,
                 float wave, int waveNode, double wavePhase, int nodeFaults, float standby, long nodeAnchor,
                 float nodeBlend, int spectrum, StarLifterMaterialRender.Reconstruction reconstruction) {
            this(ignition, load, fault, resonance, reserveFraction, ringTicks, energy, progress, recovery, engineeringTier,
                    scan, curvature, wave, waveNode, wavePhase, nodeFaults, standby, nodeAnchor, nodeBlend,
                    spectrum, reconstruction, null, null);
        }

        static Activity at(StarLifterVisualState state, double gameTick, double ringTicks, StarLifterInstallation installation) {
            float charge = state.charge(gameTick);
            float fault = state.protection(gameTick);
            var ring = state.ring();
            float load = ring.loadAt(gameTick);
            float scan = ring.scanAt(state.mode(), gameTick);
            float curvature = ring.fieldAt(state.mode(), gameTick) * Math.max(scan, charge);
            return new Activity(charge, load, fault, state.resonance() ? 1 : 0, state.reserveFraction(gameTick),
                    ringTicks, state.telemetry().energyAt(gameTick), state.telemetry().progressAt(gameTick),
                    state.recovery(gameTick), ring.tierAt(gameTick), scan, curvature, ring.waveAt(gameTick), ring.waveNode(), ring.wavePhase(),
                    ring.nodes(), state.mode() == StarLifterVisualState.Mode.IDLE ? 1 : 0, ring.nodeAnchor(),
                    ring.nodeBlendAt(gameTick), state.spectrum(), StarLifterMaterialRender.reconstruction(installation, state, gameTick));
        }

        Activity withoutOperations() { return new Activity(0, 0, 0, 0, reserveFraction, ringTicks, 0, 0, 0,
                engineeringTier, 0, 0, 1, -1, wavePhase, nodeFaults, 0, nodeAnchor, nodeBlend, spectrum,
                reconstruction, radiusState, interpolatedSpectrum); }

        Activity withRadius(StellarRadiusController.Snapshot size) {
            return new Activity(ignition, load, fault, resonance, reserveFraction, ringTicks, energy, progress, recovery,
                    engineeringTier, scan, curvature, wave, waveNode, wavePhase, nodeFaults, standby, nodeAnchor, nodeBlend,
                    spectrum, reconstruction, size.withDisplayScale(StarLifterGeometry.photosphereScale(reserveFraction)),
                    StellarSpectrum.mix(size.spectralWeights()));
        }

        StellarRadiusController.Snapshot radius() {
            return radiusState != null ? radiusState : StellarRadiusController.settled(spectrum, Math.round(engineeringTier), ringTicks)
                    .withDisplayScale(StarLifterGeometry.photosphereScale(reserveFraction));
        }

        StellarSpectrum.Profile stellarProfile() {
            return interpolatedSpectrum != null ? interpolatedSpectrum : StellarSpectrum.profile(spectrum, Math.round(engineeringTier));
        }

        float photosphereRadius() {
            return (float) radius().photosphereRadius();
        }

        float stellarScale() { return photosphereRadius() / (float) StarLifterGeometry.STAR_RADIUS; }

        int spectralColor() { return StarLifterEffects.spectralColor(spectrum, Math.round(engineeringTier)); }

        float drivePhase() { return (float) plasmaPhase(ringTicks); }

        // The shutdown envelope approaches zero asymptotically. Keep actual standby lights.
        boolean hasStreamSignal() {
            return standby > 0 || ignition > .001f || scan > .001f || fault > .001f || curvature > .35f;
        }

        // sersFlux requires a cycle above .74. Even the first bay cannot reach that before .60.
        boolean canEmitMotes() {
            return reserveFraction > 0 && ignition * reconstruction.fieldGain() > .60f && fault < .31f
                    && (nodeBlend < 1 || nodeFaults != (1 << StarLifterGeometry.COLLECTOR_COUNT) - 1);
        }

        void apply(AbstractUniform uniform) { uniform.set(ignition * reconstruction.fieldGain(), load, fault, resonance); }
        void applyRig(AbstractUniform uniform) { uniform.set(scan, curvature * reconstruction.fieldGain(), recovery, standby); }
        void applyWave(AbstractUniform uniform) { uniform.set(wave, waveNode, nodeFaults, reserveFraction); }
        void applyNodes(AbstractUniform uniform) {
            int mask = (1 << 20) - 1;
            uniform.set((float) (nodeAnchor & mask), (float) (nodeAnchor >>> 20 & mask),
                    (float) (nodeAnchor >>> 40 & mask), nodeBlend);
        }
    }

    static int spectralColor(int spectrum, int tier) {
        return StellarSpectrum.displayColor(spectrum, tier);
    }

    static void illuminate(ShaderInstance shader, Activity activity) {
        var spectrum = activity.stellarProfile();
        var light = spectrum.light();
        var radius = activity.radius();
        shader.safeGetUniform("StellarLight").set(light.x, light.y, light.z, (float) radius.photosphereRadius());
        shader.safeGetUniform("StellarReceiver").set(StellarSpectrum.compressedRadiance(radius.spectralWeights()) * spectrum.displayGain(),
                (float) radius.radiationRadius(), activity.ignition());
        StellarCoronaSystem.illuminate(shader, radius);
        shader.safeGetUniform("StellarLinear").set(StellarHdr.linearOutput() ? 1f : 0f);
    }

    static void occluders(ShaderInstance shader, Activity activity, Quaternionf heading, int meshRing) {
        var rings = StarLifterGeometry.RINGS;
        Quaternionf local = null;
        if (meshRing >= 0) local = rings.get(meshRing).orientation(activity.ringTicks()).conjugate();
        var normal = new Vector3f();
        var frame = new Quaternionf();
        for (int i = 0; i < 3; i++) {
            rings.get(i).orientation(activity.ringTicks(), frame).transform(normal.set(0, 1, 0));
            if (local != null) local.transform(normal);
            if (heading != null) heading.transform(normal);
            shader.safeGetUniform("StellarOccluder" + i).set(normal.x, normal.y, normal.z, (float) rings.get(i).radius());
        }
    }

    private static Plasma plasma;
    private static VertexBuffer corona;
    private static final Matrix4f CORONA_MODEL_VIEW = new Matrix4f();
    private static final Matrix4f COLLECTOR_FRAME = new Matrix4f();

    private static final MultiBufferSource.BufferSource BUFFERS =
            MultiBufferSource.immediate(new BufferBuilder(1024));
    private static final RenderStateShard.TransparencyStateShard PLASMA_BLEND =
            new RenderStateShard.TransparencyStateShard("shanhai_star_lifter_blend",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });
    private static final RenderType PHOTOSPHERE = plasmaLayer("shanhai_star_lifter_photosphere", true);
    private static final RenderType CORONA = plasmaLayer("shanhai_star_lifter_corona", false);

    private StarLifterEffects() {}

    static void registerShader(RegisterShadersEvent event) {
        plasma = null;
        StellarSpectrum.reload(event.getResourceProvider());
        StellarRadiusController.reload(event.getResourceProvider());
        CoronaProfile.reload(event.getResourceProvider());
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_plasma"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), shader -> {
                shader.safeGetUniform("ContactAngle").set((float) (StarLifterGeometry.collectorFaceAngle(0) - .11));
                plasma = new Plasma(shader, shader.safeGetUniform("PlasmaPhase"), shader.safeGetUniform("EyeLocal"),
                        shader.safeGetUniform("Activity"), shader.safeGetUniform("CollectorFrame"),
                        shader.safeGetUniform("StellarScale"), shader.safeGetUniform("ReserveFraction"),
                        shader.safeGetUniform("ObservationExposure"), shader.safeGetUniform("Field"));
            });
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("摘星者星面着色器加载失败", error);
        }
    }

    static boolean hasPlasma() {
        return plasma != null;
    }

    private static RenderType plasmaLayer(String name, boolean depthWrite) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
                256, false, false, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(() -> plasma == null ? null : plasma.shader()))
                        .setTransparencyState(PLASMA_BLEND)
                        .setDepthTestState(new RenderStateShard.DepthTestStateShard(
                                depthWrite ? "lequal" : "always", depthWrite ? GL11.GL_LEQUAL : GL11.GL_ALWAYS))
                        .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, depthWrite))
                        .setCullState(new RenderStateShard.CullStateShard(depthWrite))
                        .createCompositeState(false));
    }

    static VertexBuffer bakeSurface() {
        return StarLifterRenderer.uploadMesh(DefaultVertexFormat.POSITION_TEX_COLOR,
                builder -> StarLifterGeometry.star((surface, a, b, c, d) -> {
                    surfaceVertex(builder, a);
                    surfaceVertex(builder, b);
                    surfaceVertex(builder, c);
                    surfaceVertex(builder, d);
                }));
    }

    private static void surfaceVertex(VertexConsumer vertices, StarLifterGeometry.Point point) {
        vertices.vertex(point.x(), point.y(), point.z()).uv(0, 0).color(255, 255, 255, 255).endVertex();
    }

    static void drawPlasma(VertexBuffer surface, Matrix4f pose, Matrix4f projection, Vec3 eye,
                           Vec3 cameraUp, Quaternionf heading, double ticks, Activity activity, float exposure, float detail) {
        drawPlasma(surface, pose, projection, eye, cameraUp, heading, ticks, activity, exposure, detail, true, true);
    }

    static void drawPlasma(VertexBuffer surface, Matrix4f pose, Matrix4f projection, Vec3 eye,
                           Vec3 cameraUp, Quaternionf heading, double ticks, Activity activity, float exposure, float detail,
                           boolean surfaceVisible, boolean atmosphereVisible) {
        drawPlasma(surface, pose, projection, eye, heading, ticks, activity, exposure, detail, surfaceVisible,
                atmosphereVisible, 0, 0);
    }

    static void drawPlasma(VertexBuffer surface, Matrix4f pose, Matrix4f projection, Vec3 eye,
                           Quaternionf heading, double ticks, Activity activity, float exposure, float detail,
                           boolean surfaceVisible, boolean atmosphereVisible, int ringMask, long seed) {
        float phase = (float) plasmaPhase(ticks);
        plasma.phase().set(phase);
        plasma.shader().safeGetUniform("StellarAge").set((float) ticks);
        plasma.eye().set((float) eye.x, (float) eye.y, (float) eye.z);
        float stellarScale = activity.stellarScale();
        plasma.stellarScale().set(stellarScale);
        plasma.reserveFraction().set(activity.reserveFraction());
        plasma.observationExposure().set(exposure * (CoronaInspector.exposure > 0 && !StellarHdr.linearOutput()
                ? CoronaInspector.exposure : 1));
        plasma.field().set(StarLifterFx.CONTAINMENT.enabled() ? activity.ignition() * activity.reconstruction().fieldGain() : 0,
                activity.energy(), activity.drivePhase());
        activity.apply(plasma.activity());
        activity.applyRig(plasma.shader().safeGetUniform("Rig"));
        activity.applyWave(plasma.shader().safeGetUniform("Wave"));
        activity.applyNodes(plasma.shader().safeGetUniform("Nodes"));
        plasma.shader().safeGetUniform("EngineeringTier").set(activity.engineeringTier());
        activity.stellarProfile().apply(plasma.shader());
        var inspection = plasma.shader().safeGetUniform("StellarInspectionColor");
        var commonSpectrum = CoronaInspector.spectrum;
        if (commonSpectrum == null) inspection.set(1f, 1f, 1f, 0f);
        else inspection.set(commonSpectrum[0], commonSpectrum[1], commonSpectrum[2], 1f);
        plasma.shader().safeGetUniform("StellarLinear").set(StellarHdr.linearOutput() ? 1f : 0f);
        var size = activity.radius();
        float radius = (float) size.photosphereRadius();
        plasma.shader().safeGetUniform("SurfaceRelief").set((float) size.radiusPerturbation() / radius);
        plasma.shader().safeGetUniform("SurfaceDetail").set(Math.clamp(detail, 0, 2));
        if (activity.ignition() > .46f || activity.fault() > 0 || activity.curvature() > 0) {
            plasma.collectorFrame().set(COLLECTOR_FRAME.rotation(heading)
                    .rotate(StarLifterGeometry.RINGS.get(StarLifterGeometry.COLLECTOR).orientation(activity.ringTicks())).transpose());
        }
        if (surfaceVisible) {
            PHOTOSPHERE.setupRenderState();
            try (var profile = StarLifterProfile.begin("StellarSurface", true)) {
                surface.bind();
                surface.drawWithShader(pose, projection, plasma.shader());
                StarLifterProfile.draw(profile, 1, 6 * 16 * 16 * 4, 0);
            } finally {
                VertexBuffer.unbind();
                PHOTOSPHERE.clearRenderState();
            }
        }

        if (!atmosphereVisible || !CoronaInspector.visible) return;
        CORONA_MODEL_VIEW.set(RenderSystem.getModelViewMatrix()).mul(pose);
        if (!StellarCoronaSystem.bind(plasma.shader(), CORONA_MODEL_VIEW, projection, heading, ticks,
                activity, size, ringMask, seed, detail, surfaceVisible)) return;
        prepareCorona();
        CORONA.setupRenderState();
        try (var profile = StarLifterProfile.begin("CoronaVolume", true)) {
            corona.bind();
            corona.drawWithShader(CORONA_MODEL_VIEW, projection, plasma.shader());
            StarLifterProfile.draw(profile, 1, 4, 0);
        } finally {
            VertexBuffer.unbind();
            plasma.shader().setSampler("CoronaSceneDepth", null);
            CORONA.clearRenderState();
        }
    }

    static void prepareCorona() {
        if (corona != null) return;
        try (var profile = StarLifterProfile.begin("ResourceUpdate", true)) {
            corona = StarLifterRenderer.uploadMesh(DefaultVertexFormat.POSITION_TEX_COLOR, builder -> {
                builder.vertex(-1, -1, 0).uv(2, 0).color(255, 255, 255, 255).endVertex();
                builder.vertex(1, -1, 0).uv(3, 0).color(255, 255, 255, 255).endVertex();
                builder.vertex(1, 1, 0).uv(3, 1).color(255, 255, 255, 255).endVertex();
                builder.vertex(-1, 1, 0).uv(2, 1).color(255, 255, 255, 255).endVertex();
            });
            StarLifterProfile.draw(profile, 0, 0, 4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize());
        }
    }

    static void release() {
        StellarSpectrum.release();
        CoronaDepth.release();
        if (corona != null) {
            corona.close();
            corona = null;
        }
    }

    static void drawCollectors(Matrix4f pose, Matrix4f projection, Quaternionf heading, double ticks, Activity activity,
                               float detail, int ringMask, boolean stellar,
                               boolean fixed, boolean collectors, StarLifterRig.Inlet inlet) {
        if (!collectors || !activity.hasStreamSignal()) return;
        try (var profile = StarLifterProfile.begin("Collectors", true)) {
            if (fixed) drawClasps(pose, heading, activity.ringTicks(), .28f + .72f * activity.ignition(), profile);
            if (StarLifterStreams.available()) {
                try (var ribbons = StarLifterProfile.begin("RibbonDraw", true)) {
                    var submission = StarLifterStreams.draw(pose, projection, heading, ticks, activity, detail,
                            ringMask, stellar, fixed, inlet);
                    submission.record(ribbons);
                    submission.record(profile);
                }
            }
        }
    }

    private static void drawClasps(Matrix4f pose, Quaternionf heading, double ticks, float strength,
                                   StarLifterProfile profile) {
        RenderType layer = HostFxDraw.beamLayer();
        var vertices = BUFFERS.getBuffer(layer);
        var installation = new Matrix4f(pose).rotate(heading);
        int count = 0;
        double angle = StarLifterGeometry.RINGS.get(StarLifterGeometry.OUTER_RING).rimDegrees(ticks);
        for (Vec3 latch : StarLifterStructure.claspInnerCenters()) {
            count += drawClaspPulse(vertices, installation, latch, angle, strength);
        }
        BUFFERS.endBatch(layer);
        StarLifterProfile.draw(profile, count == 0 ? 0 : 1, count, count * DefaultVertexFormat.POSITION_COLOR.getVertexSize());
    }

    private static int drawClaspPulse(VertexConsumer vertices, Matrix4f pose, Vec3 latch, double rimDegrees, float strength) {
        double advance = StarLifterGeometry.claspProgress(latch.z, rimDegrees);
        if (advance <= 0 || advance >= 1) return 0;
        // 两道短线沿上下扣爪的内沿滑动，截面和结构阴影由实体方块提供。
        double scale = StarLifterGeometry.DEFAULT_RADIUS;
        double x = (latch.x + 13.3 - 11.6 * advance) / scale;
        double length = 1.2 / scale;
        double width = .42 / scale;
        double z = latch.z / scale;
        int alpha = (int) (210 * strength * Math.sin(Math.PI * advance));
        for (int face = -1; face <= 1; face += 2) {
            double y = face * 6.37 / scale;
            lightVertex(vertices, pose, new Vec3(x - length, y, z - width), 72, 175, 255, 0);
            lightVertex(vertices, pose, new Vec3(x, y, z - width), 97, 213, 255, alpha);
            lightVertex(vertices, pose, new Vec3(x, y, z + width), 97, 213, 255, alpha);
            lightVertex(vertices, pose, new Vec3(x - length, y, z + width), 72, 175, 255, 0);
        }
        return 8;
    }

    static double plasmaPhase(double ticks) {
        return (ticks % PLASMA_PERIOD) * (TAU / PLASMA_PERIOD);
    }

    private static void lightVertex(VertexConsumer vertices, Matrix4f pose, Vec3 point, int red, int green, int blue, int alpha) {
        vertices.vertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .color(red, green, blue, alpha).endVertex();
    }
}
