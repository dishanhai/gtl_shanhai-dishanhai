package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterBootTimeline;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL33;

/** Draws the world renderer's meshes and effects into the loading pass's linear colour/depth target. */
public final class StarLifterLoadingRenderer {
    private StarLifterLoadingRenderer() {}

    /** Borrowed for a single submission. The offscreen probe supplies its own atlas and meshes. */
    public record Assets(int atlas, int sprites, VertexBuffer sphere, VertexBuffer[] rings) {}

    /** Both clocks are in game ticks. A negative spectrum selects the temperature control. */
    public record Frame(double ticks, double ringTicks, float reveal, float star, float scan, float nodes,
                        float field, float flow, float stress, float reserve, int tier, int spectrum, int kelvin,
                        float brightness, int ringCount, int surface, int structure, int fieldDetail,
                        int transportDetail, int quality) {}

    /** The caller owns the target, viewport, RenderSystem matrices and GL state restoration. */
    public static void draw(Matrix4f view, Matrix4f projection, Frame frame, Assets assets) {
        boolean star = frame.surface > 0 && frame.star > 0;
        int rings = frame.structure > 0 && frame.reveal > 0
                ? Math.clamp(frame.ringCount, 0, StarLifterGeometry.RINGS.size()) : 0;
        if (!star && rings == 0) return;
        if (star && !StarLifterEffects.hasPlasma()) throw new IllegalStateException("Missing star_lifter_plasma");
        if (assets == null) assets = StarLifterRenderer.loadingAssets();
        var heading = new Quaternionf();
        var activity = activity(frame);
        try (var ignored = StellarHdr.beginLinear()) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL33.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            int mask = rings == 0 ? 0 : drawStructure(view, projection, frame, assets, rings, heading, activity);
            if (star) {
                var eye = new Vec3(view.originAffine(new Vector3f()));
                StarLifterEffects.drawPlasma(assets.sphere, view, projection, eye, heading, frame.ticks, activity,
                        frame.star * frame.brightness, Math.min(frame.surface - 1, frame.quality),
                        true, frame.surface >= 2, frame.fieldDetail > 0 ? mask : 0, 0);
            }
            int detail = Math.min(frame.quality + 1, Math.max(frame.fieldDetail, frame.transportDetail));
            if (detail > 0 && StarLifterStreams.available()) {
                int transport = frame.transportDetail > 0 && activity.load() > 0 ? mask : 0;
                StarLifterStreams.draw(view, projection, heading, frame.ticks, activity, detail, transport, star,
                        (transport & (1 << StarLifterGeometry.OUTER_RING)) != 0,
                        StarLifterRig.inlet(activity.reconstruction()));
            }
        }
    }

    private static StarLifterEffects.Activity activity(Frame frame) {
        int tier = Math.clamp(frame.tier, 1, 4);
        int spectrum = frame.spectrum;
        if (spectrum < 0) {
            // Pick the nearest red, yellow or white main-sequence model using the loaded resource pack.
            spectrum = 1;
            for (int i = 2; i <= 3; i++) {
                if (Math.abs(StellarSpectrum.profile(i, tier).temperature() - frame.kelvin)
                        < Math.abs(StellarSpectrum.profile(spectrum, tier).temperature() - frame.kelvin)) spectrum = i;
            }
        }
        var profile = StellarSpectrum.profile(spectrum, tier);
        if (frame.spectrum < 0) {
            profile = new StellarSpectrum.Profile(frame.kelvin, profile.displayGain(), profile.temperatureRange(),
                    profile.convection(), profile.limb(), profile.magnetism(), profile.continuum(), profile.lines());
        }
        var radius = StellarRadiusController.settled(spectrum, tier, frame.ticks)
                .withDisplayScale(StarLifterGeometry.photosphereScale(frame.reserve));
        float field = frame.fieldDetail > 0 ? frame.field : 0;
        float scan = frame.fieldDetail > 0 ? frame.scan : 0;
        float flow = frame.transportDetail > 0 ? frame.flow : 0;
        float charge = Math.clamp(Math.max(field, flow), 0, 1);
        return new StarLifterEffects.Activity(charge, flow, frame.stress, 0, frame.reserve, frame.ringTicks,
                frame.nodes, flow, 0, tier, scan, field, 1, -1, 0, 0, 0, 0, frame.nodes, spectrum,
                new StarLifterMaterialRender.Reconstruction(tier, tier, StarLifterMaterialState.DURATION), radius, profile);
    }

    private static int drawStructure(Matrix4f view, Matrix4f projection, Frame frame, Assets assets, int rings,
                                     Quaternionf heading, StarLifterEffects.Activity activity) {
        var material = StarLifterTerminalPreview.materialShader();
        if (material == null) throw new IllegalStateException("Missing star_lifter_observation");
        int detail = Math.min(frame.structure, frame.quality + 1);
        var motion = new StarLifterMaterialRender.Animation((float) (frame.ringTicks / 60 % 96),
                (float) (frame.ticks / 20 % 288), activity.ignition(), activity.load(), frame.nodes,
                frame.stress, detail, true, activity.scan(), 0, 0, 0);
        RenderSystem.setShaderTexture(0, assets.atlas);
        material.setSampler("MaterialSprites", assets.sprites);
        material.setSampler("MaterialCells", null);
        material.safeGetUniform("WorldSurface").set(0);
        material.safeGetUniform("LegacySurface").set(0);
        material.safeGetUniform("MetricScale").set(StarLifterGeometry.DEFAULT_RADIUS / 2);
        material.safeGetUniform("ObservationLight").set(.42f);
        material.safeGetUniform("Engineering").set(0f);
        material.safeGetUniform("StructureTransparency").set(0f);
        material.safeGetUniform("StructureDepthOnly").set(0);
        material.safeGetUniform("StudyBackDepth").set(0f);
        material.safeGetUniform("SelectionSweep").set(1f);
        var timeline = activity.reconstruction();
        material.safeGetUniform("MaterialTier").set(timeline.tier());
        material.safeGetUniform("MaterialTimeline").set(timeline.from(), timeline.tier(), timeline.age(), 127f);
        motion.bind(material);
        StarLifterEffects.illuminate(material, activity);

        int mask = 0;
        int sampler = StarLifterMaterialRender.bindWorldAtlas(assets.atlas);
        try {
            // Stretch the terminal boot cues over the loading screen's existing reveal interval.
            float cue = StarLifterBootTimeline.cueTime(frame.reveal);
            var pose = new Matrix4f();
            for (int i = 0; i < rings; i++) {
                float sweep = StarLifterBootTimeline.ringSweep(cue, i);
                if (sweep <= 0) continue;
                float finish = StarLifterBootTimeline.ringMaterial(cue, i);
                pose.set(view).rotate(StarLifterGeometry.RINGS.get(i).orientation(frame.ringTicks));
                drawSurface(assets.rings[i], pose, projection, material, activity, i, sweep, finish);
                if (finish >= 1) mask |= 1 << i;
            }
            if ((mask & (1 << StarLifterGeometry.OUTER_RING)) != 0) {
                drawSurface(StarLifterTerminalPreview.fixedMesh(), view, projection, material, activity, -1, 1, 1);
            }
        } finally {
            material.safeGetUniform("RingSweep").set(1f);
            material.safeGetUniform("MaterialSweep").set(1f);
            if (sampler >= 0) GL33.glBindSampler(0, sampler);
            VertexBuffer.unbind();
        }
        StarLifterRig.drawWithAtlas(view, projection, heading, activity, frame.ticks, detail, mask,
                StarLifterGeometry.DEFAULT_RADIUS, assets.atlas, assets.sprites, motion);
        return mask;
    }

    private static void drawSurface(VertexBuffer mesh, Matrix4f pose, Matrix4f projection, ShaderInstance material,
                                    StarLifterEffects.Activity activity, int ring, float sweep, float finish) {
        material.safeGetUniform("RingSweep").set(sweep);
        material.safeGetUniform("MaterialSweep").set(finish);
        StarLifterMaterialRender.surface(material, ring);
        StarLifterEffects.occluders(material, activity, null, ring);
        mesh.bind();
        mesh.drawWithShader(pose, projection, material);
    }
}
