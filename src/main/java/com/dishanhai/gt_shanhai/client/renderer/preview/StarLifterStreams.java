package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.GL_LEQUAL;

/** A shared ribbon mesh stores the original curve samples; only their phase and transforms change. */
final class StarLifterStreams {
    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_TEX;
    private static Program program;
    private static final RenderType LAYER = RenderType.create("shanhai_star_lifter_streams", FORMAT,
            VertexFormat.Mode.QUADS, 256, false, false, RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> program == null ? null : program.shader()))
                    .setTransparencyState(new RenderStateShard.TransparencyStateShard("shanhai_star_lifter_premultiplied",
                            () -> {
                                RenderSystem.enableBlend();
                                RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                            }, () -> {
                                RenderSystem.disableBlend();
                                RenderSystem.defaultBlendFunc();
                            }))
                    .setDepthTestState(new RenderStateShard.DepthTestStateShard("lequal", GL_LEQUAL))
                    .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, false))
                    .setCullState(new RenderStateShard.CullStateShard(false))
                    .createCompositeState(false));

    private record Program(ShaderInstance shader, AbstractUniform phase, AbstractUniform activity,
                           AbstractUniform visibility, AbstractUniform[] rings, AbstractUniform heading,
                           AbstractUniform starRadius, AbstractUniform energy, AbstractUniform detail,
                           AbstractUniform engineeringTier, AbstractUniform rig, AbstractUniform wave, AbstractUniform waveFrame) {}
    private record Mesh(VertexBuffer buffer, int vertices, Submission submission) {}

    record Submission(int draws, int vertices) {
        static final Submission NONE = new Submission(0, 0);

        void record(StarLifterProfile sample) {
            StarLifterProfile.draw(sample, draws, vertices, 0);
        }
    }
    private static final Mesh[] MESHES = new Mesh[Quality.values().length];
    private static final Mesh[] PARTICLES = new Mesh[Quality.values().length];
    private static final Matrix4f ORIENTATION = new Matrix4f();
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final Quaternionf RING_ORIENTATION = new Quaternionf();

    enum Quality {
        FAR(12, 10, 0, 0, 1, 6, 4, 0),
        MEDIUM(12, 14, 0, 0, 2, 9, 6, 0),
        NEAR(12, 18, 3, 12, 3, 12, 9, 8),
        ULTRA(12, 21, 3, 15, 3, 15, 10, 12),
        CINEMATIC(12, 24, 6, 18, 3, 18, 12, 16);

        private static final Quality[] TIERS = values();

        static Quality at(float detail) { return TIERS[Math.clamp((int) Math.ceil(detail), 0, 4)]; }

        final int beams, beamSteps, filaments, filamentSteps;
        final int couplings, couplingSteps, trackSteps, motes;

        Quality(int beams, int beamSteps, int filaments, int filamentSteps,
                int couplings, int couplingSteps, int trackSteps, int motes) {
            this.beams = beams;
            this.beamSteps = beamSteps;
            this.filaments = filaments;
            this.filamentSteps = filamentSteps;
            this.couplings = couplings;
            this.couplingSteps = couplingSteps;
            this.trackSteps = trackSteps;
            this.motes = motes;
        }
    }

    private StarLifterStreams() {}

    static void register(RegisterShadersEvent event) {
        program = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_streams"), FORMAT), shader -> {
                var rings = StarLifterGeometry.RINGS;
                shader.safeGetUniform("CollectorRadius").set((float) StarLifterGeometry.collectorFaceRadius());
                shader.safeGetUniform("RingRadius").set((float) rings.get(0).radius(), (float) rings.get(1).radius(),
                        (float) rings.get(2).radius(), (float) rings.get(3).radius());
                shader.safeGetUniform("RingWidth").set((float) rings.get(0).width(), (float) rings.get(1).width(),
                        (float) rings.get(2).width(), (float) rings.get(3).width());
                shader.safeGetUniform("RingHeight").set((float) rings.get(0).height(), (float) rings.get(1).height(),
                        (float) rings.get(2).height(), (float) rings.get(3).height());
                var control = StarLifterStructure.controlAnchor();
                shader.safeGetUniform("ControlAnchor").set((float) control.x, (float) control.y, (float) control.z,
                        1 / StarLifterGeometry.DEFAULT_RADIUS);
                shader.safeGetUniform("CollectorAngle").set((float) StarLifterGeometry.collectorFaceAngle(0),
                        (float) (StarLifterGeometry.collectorFaceAngle(1) - StarLifterGeometry.collectorFaceAngle(0)));
                program = new Program(shader, shader.safeGetUniform("PlasmaPhase"), shader.safeGetUniform("Activity"),
                        shader.safeGetUniform("Visibility"), new AbstractUniform[]{shader.safeGetUniform("Ring0"),
                        shader.safeGetUniform("Ring1"), shader.safeGetUniform("Ring2"), shader.safeGetUniform("Ring3")},
                        shader.safeGetUniform("Heading"), shader.safeGetUniform("StarRadius"),
                        shader.safeGetUniform("Energy"), shader.safeGetUniform("Detail"), shader.safeGetUniform("EngineeringTier"),
                        shader.safeGetUniform("Rig"), shader.safeGetUniform("Wave"), shader.safeGetUniform("WaveFrame"));
            });
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("摘星者采集流着色器加载失败", error);
        }
    }

    static boolean available() {
        return program != null;
    }

    static void prepareMeshes() {
        for (var quality : Quality.TIERS) {
            mesh(quality, false);
            if (quality.motes > 0) mesh(quality, true);
        }
    }

    private static Mesh mesh(Quality quality, boolean particles) {
        var cached = particles ? PARTICLES : MESHES;
        var mesh = cached[quality.ordinal()];
        if (mesh != null) return mesh;
        try (var profile = StarLifterProfile.begin("ResourceUpdate", true)) {
            int[] vertices = {0};
            var buffer = StarLifterRenderer.uploadMesh(FORMAT, builder -> vertices[0] = particles
                    ? paths(builder, 7, 0, quality.motes, 1, 1) : writeMesh(builder, quality));
            // A particle draw always follows the matching curves. Cache both possible totals at upload.
            var total = particles ? new Submission(2, mesh(quality, false).vertices() + vertices[0])
                    : new Submission(1, vertices[0]);
            mesh = new Mesh(buffer, vertices[0], total);
            cached[quality.ordinal()] = mesh;
            StarLifterProfile.draw(profile, 0, 0, mesh.vertices() * FORMAT.getVertexSize());
            return mesh;
        }
    }

    // Keep the original descriptor used by the spectrum probe when loading a previous renderer.
    static int draw(Matrix4f pose, Matrix4f projection, Quaternionf heading, double ticks,
                    StarLifterEffects.Activity activity, float detail, int ringMask, boolean stellar,
                    boolean fixed, boolean collection) {
        return collection ? draw(pose, projection, heading, ticks, activity, detail, ringMask, stellar, fixed,
                StarLifterRig.inlet(activity.reconstruction())).vertices() : 0;
    }

    static Submission draw(Matrix4f pose, Matrix4f projection, Quaternionf heading, double ticks,
                           StarLifterEffects.Activity activity, float detail, int ringMask, boolean stellar,
                           boolean fixed, StarLifterRig.Inlet inlet) {
        if (!activity.hasStreamSignal()) return Submission.NONE;
        var quality = Quality.at(detail);
        var mesh = mesh(quality, false);
        boolean showMotes = quality.motes > 0 && stellar && (ringMask & (1 << StarLifterGeometry.COLLECTOR)) != 0
                && activity.canEmitMotes() && StarLifterFx.PARTICLES.enabled();
        var particles = showMotes ? mesh(quality, true) : null;
        var rings = StarLifterGeometry.RINGS;
        program.phase().set((float) StarLifterEffects.plasmaPhase(ticks));
        activity.apply(program.activity());
        activity.applyRig(program.rig());
        activity.applyWave(program.wave());
        activity.applyNodes(program.shader().safeGetUniform("Nodes"));
        program.energy().set(activity.drivePhase(), activity.energy(), activity.progress(), activity.recovery());
        int modules = (StarLifterFx.CALIBRATION.enabled() ? 1 : 0) | (StarLifterFx.CONTAINMENT.enabled() ? 2 : 0)
                | (StarLifterFx.AXIAL_FLOW.enabled() ? 4 : 0) | (StarLifterFx.TRAILS.enabled() ? 8 : 0);
        program.detail().set(detail, modules);
        program.engineeringTier().set((float) activity.engineeringTier());
        program.shader().safeGetUniform("Inlet").set(inlet.depth(), inlet.sliding());
        var size = activity.radius();
        var spectrum = activity.stellarProfile();
        var light = spectrum.light();
        program.starRadius().set((float) size.photosphereRadius());
        program.shader().safeGetUniform("StreamSpectrum").set(light.x, light.y, light.z);
        program.shader().safeGetUniform("CollectionFlux").set((float) Math.clamp(.46
                + .38 * Math.sqrt(size.solidAngle(size.collectionRadius()) * spectrum.displayGain()), .46, 1.35));
        program.shader().safeGetUniform("StellarLinear").set(StellarHdr.linearOutput() ? 1f : 0f);
        program.visibility().set(ringMask, stellar ? 1f : 0f, fixed ? 1f : 0f);
        program.heading().set(ORIENTATION.rotation(heading));
        for (int i = 0; i < rings.size(); i++) {
            program.rings()[i].set(ORIENTATION.rotation(heading).rotate(rings.get(i).orientation(activity.ringTicks(), RING_ORIENTATION)));
        }
        if (activity.wave() < 1f) program.waveFrame().set(ORIENTATION.rotation(heading)
                .rotate(rings.getFirst().orientation(activity.wavePhase(), RING_ORIENTATION)));
        LAYER.setupRenderState();
        try {
            MODEL_VIEW.set(RenderSystem.getModelViewMatrix()).mul(pose);
            try (var sample = StarLifterProfile.begin("CollectorCurves", true)) {
                mesh.buffer().bind();
                mesh.buffer().drawWithShader(MODEL_VIEW, projection, program.shader());
                StarLifterProfile.draw(sample, 1, mesh.vertices(), 0);
            }
            if (particles != null) {
                try (var sample = StarLifterProfile.begin("CollectorParticles", true)) {
                    particles.buffer().bind();
                    particles.buffer().drawWithShader(MODEL_VIEW, projection, program.shader());
                    StarLifterProfile.draw(sample, 1, particles.vertices(), 0);
                }
            }
        } finally {
            VertexBuffer.unbind();
            LAYER.clearRenderState();
        }
        return (particles == null ? mesh : particles).submission();
    }

    private static int writeMesh(BufferBuilder builder, Quality quality) {
        int vertices = paths(builder, 1, 0, quality.beams, quality.beamSteps, 1);
        for (int ring = 0; ring < StarLifterGeometry.RINGS.size(); ring++) {
            int first = ring * 4;
            if (quality == Quality.FAR) {
                vertices += paths(builder, 2, first, 1, quality.trackSteps, 2);
                vertices += paths(builder, 2, first + 2, 1, quality.trackSteps, 2);
            } else {
                int pulses = ring == StarLifterGeometry.OUTER_RING ? 4 : 3;
                vertices += paths(builder, 2, first, pulses, quality.trackSteps, 2);
            }
        }
        vertices += paths(builder, 3, 0, quality.filaments, quality.filamentSteps, 1);
        vertices += paths(builder, 4, 0, quality.beams, quality.trackSteps + 4, 1);
        vertices += paths(builder, 5, 0, quality.ordinal() >= Quality.NEAR.ordinal() ? 8 : 4,
                quality.trackSteps, 1);
        vertices += paths(builder, 6, 0, quality.couplings * 2, quality.couplingSteps, 1);
        vertices += paths(builder, 8, 0, StarLifterGeometry.RINGS.size() * 6, 1, 1);
        vertices += paths(builder, 9, 0, 4, quality.beamSteps, 1);
        vertices += paths(builder, 10, 0, 2 + quality.ordinal(), 32, 1);
        vertices += paths(builder, 11, 0, 2, 32, 1);
        vertices += paths(builder, 12, 0, StarLifterGeometry.COLLECTOR_COUNT, 8, 1);
        vertices += paths(builder, 13, 0, 1, 48, 1);
        return vertices;
    }

    private static int paths(BufferBuilder builder, int family, int first, int count, int steps, int axes) {
        for (int i = first; i < first + count; i++) {
            for (int step = 0; step < steps; step++) {
                float a = (float) step / steps;
                float b = (float) (step + 1) / steps;
                for (int axis = 0; axis < axes; axis++) {
                    // The fragment shader reconstructs the center line across the full signed width.
                    builder.vertex(a, i, -1).uv(family, axis).endVertex();
                    builder.vertex(b, i, -1).uv(family, axis).endVertex();
                    builder.vertex(b, i, 1).uv(family, axis).endVertex();
                    builder.vertex(a, i, 1).uv(family, axis).endVertex();
                }
            }
        }
        return count * steps * axes * 4;
    }

    static void release() {
        for (int i = 0; i < MESHES.length; i++) {
            if (MESHES[i] != null) {
                MESHES[i].buffer().close();
                MESHES[i] = null;
            }
            if (PARTICLES[i] != null) {
                PARTICLES[i].buffer().close();
                PARTICLES[i] = null;
            }
        }
    }
}
