package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterFx;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import static org.lwjgl.opengl.GL11.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.CoronaProfile.Parameter.*;

/** Submission, depth and per-instance inputs for the shared GLSL volume. */
final class StellarCoronaSystem {
    private static final Matrix4f CLIP = new Matrix4f(), INVERSE = new Matrix4f();
    private static final Vector4f CORNER = new Vector4f();
    private static final Quaternionf RING_FRAME = new Quaternionf();
    private static final Vector3f RING_VECTOR = new Vector3f();
    private static final int[] VIEWPORT = new int[4];
    private static final String[] WEIGHTS = names("CoronaWeight", 4);
    private static final String[] PARAMETERS = names("CoronaProfile", 11);
    private static final String[] SPECTRUM = names("CoronaSpectrum", 3);
    private static final String[] EVENT_AXIS = names("CoronaEvent", CoronaEvents.Kind.values().length);
    private static final String[] EVENT_PHASE = names("CoronaEventPhase", 3);
    private static final String[] RING_AXIS = names("CoronaRing", StarLifterGeometry.RINGS.size());
    private static final String[] RING_ANCHOR = names("CoronaAnchor", StarLifterGeometry.RINGS.size());

    private StellarCoronaSystem() {}

    static float extent(StellarRadiusController.Snapshot size) {
        return size.photosphereRadius() + (size.coronaRadius() - size.photosphereRadius()) * CoronaInspector.thickness;
    }

    static void illuminate(ShaderInstance shader, StellarRadiusController.Snapshot size) {
        var corona = CoronaProfile.mix(size.spectralWeights());
        var spectrum = corona.spectralProfile();
        float gain = CoronaInspector.visible ? Math.min(.32f, .009f * corona.value(DENSITY_SCALE)
                * (corona.value(SCATTERING_INTENSITY) + corona.value(EMISSION_INTENSITY) * spectrum[7])) : 0;
        // Only the visible bands illuminate physical receivers. Display pseudocolor stays in the volume.
        shader.safeGetUniform("CoronaReceiver").set(gain * (.35f * spectrum[0] + .65f * spectrum[4]),
                gain * (.35f * spectrum[1] + .65f * spectrum[5]),
                gain * (.35f * spectrum[2] + .65f * spectrum[6]), extent(size));
    }

    static boolean bind(ShaderInstance shader, Matrix4f modelView, Matrix4f projection, Quaternionf heading,
                        double ticks, StarLifterEffects.Activity activity, StellarRadiusController.Snapshot size,
                        int ringMask, long seed, float detail, boolean drawSurface) {
        float radius = size.photosphereRadius();
        float outer = extent(size);
        CLIP.set(projection).mul(modelView);
        if (!bounds(shader, outer)) return false;
        shader.safeGetUniform("CoronaInverseClip").set(CLIP.invert(INVERSE));
        var profile = CoronaProfile.mix(size.spectralWeights());
        setGroups(shader, WEIGHTS, CoronaInspector.weights(profile));
        setGroups(shader, PARAMETERS, profile.parameters());
        float[] colors = profile.spectralProfile();
        if (CoronaInspector.spectrum != null) {
            colors = colors.clone();
            for (int offset = 0; offset < colors.length; offset += 4) {
                System.arraycopy(CoronaInspector.spectrum, 0, colors, offset, 3);
            }
        }
        setGroups(shader, SPECTRUM, colors);
        float inner = Math.clamp(profile.value(CoronaProfile.Parameter.INNER_RADIUS) + CoronaInspector.innerOffset,
                1, 1 + .65f * (outer / radius - 1));
        shader.safeGetUniform("CoronaBounds").set(radius, outer / radius, inner, size.chromosphereThickness() / radius);
        shader.safeGetUniform("CoronaProminenceLimit").set(size.prominenceMaxHeight() / radius);

        float diameter = Math.abs(projection.m11()) * VIEWPORT[3] * outer / approximateViewDistance(modelView, projection);
        var lod = profile.lodPolicy();
        int samples = CoronaInspector.captureQuality ? lod.captureSamples()
                : diameter < lod.farPixels() ? lod.farSamples()
                : diameter < lod.nearPixels() || detail < .8f ? lod.middleSamples() : lod.nearSamples();
        float features = smooth(Math.clamp((diameter - lod.farPixels() * .55f)
                / (lod.nearPixels() - lod.farPixels() * .55f), 0, 1));
        shader.safeGetUniform("CoronaQuality").set((float) samples, features, (float) CoronaInspector.field.ordinal(),
                drawSurface ? 0f : 1f);

        float coupling = ringMask == 0 || !StarLifterFx.CONTAINMENT.enabled() ? 0
                : Math.clamp((.48f * activity.ignition() + .45f * activity.load() + .29f * activity.curvature()
                + .44f * activity.fault()) * activity.reconstruction().fieldGain(), 0, 1);
        var phase = StarLifterEffects.plasmaPhase(ticks);
        shader.safeGetUniform("CoronaClock").set((float) phase, coupling, activity.fault(),
                ((int) (seed ^ (seed >>> 32)) & 65535) * (1f / 65536f));
        var motion = CoronaProfile.motion(size.spectralWeights(), ticks);
        shader.safeGetUniform("CoronaMotion").set(motion[0], motion[1], motion[2], motion[3]);
        try (var sample = StarLifterProfile.begin("CoronaMagneticTopology", false)) {
            for (int i = 0; i < RING_AXIS.length; i++) {
                var ring = StarLifterGeometry.RINGS.get(i);
                boolean active = coupling > 0 && (ringMask & 1 << i) != 0;
                ring.orientation(activity.ringTicks(), RING_FRAME);
                RING_FRAME.transform(RING_VECTOR.set(0, 1, 0));
                heading.transform(RING_VECTOR);
                shader.safeGetUniform(RING_AXIS[i]).set(RING_VECTOR.x, RING_VECTOR.y, RING_VECTOR.z,
                        active ? (float) (i == StarLifterGeometry.COLLECTOR
                                ? StarLifterGeometry.collectorFaceRadius() : ring.radius()) / radius : 0);
                float angle = (float) StarLifterGeometry.collectorFaceAngle(i * 3);
                RING_FRAME.transform(RING_VECTOR.set((float) Math.cos(angle), 0, (float) Math.sin(angle)));
                heading.transform(RING_VECTOR);
                shader.safeGetUniform(RING_ANCHOR[i]).set(RING_VECTOR.x, RING_VECTOR.y, RING_VECTOR.z,
                        active ? .45f + .55f * activity.nodeBlend() : 0);
            }
        }
        try (var sample = StarLifterProfile.begin("CoronaEventSchedule", false)) {
            var events = CoronaEvents.sample(profile, seed, ticks, activity, coupling,
                    CoronaInspector.event, CoronaInspector.eventStart(ticks));
            var phases = new float[EVENT_PHASE.length * 4];
            for (int i = 0; i < events.length; i++) {
                var event = events[i];
                var uniform = shader.safeGetUniform(EVENT_AXIS[i]);
                if (event == null) uniform.set(0f, 1f, 0f, 0f);
                else {
                    uniform.set(event.x(), event.y(), event.z(), event.strength());
                    phases[i] = event.phase();
                }
            }
            setGroups(shader, EVENT_PHASE, phases);
        }
        return true;
    }

    private static float approximateViewDistance(Matrix4f modelView, Matrix4f projection) {
        float scale = (float) Math.sqrt(modelView.m00() * modelView.m00()
                + modelView.m01() * modelView.m01() + modelView.m02() * modelView.m02());
        return Math.max(.001f, (projection.m23() * modelView.m32() + projection.m33()) / scale);
    }

    private static boolean bounds(ShaderInstance shader, float outer) {
        glGetIntegerv(GL_VIEWPORT, VIEWPORT);
        int w = VIEWPORT[2], h = VIEWPORT[3];
        float minX = 1, minY = 1, maxX = -1, maxY = -1;
        int clipped = 0;
        for (int i = 0; i < 8; i++) {
            CLIP.transform(CORNER.set((i & 1) == 0 ? -outer : outer,
                    (i & 2) == 0 ? -outer : outer, (i & 4) == 0 ? -outer : outer, 1));
            if (CORNER.w <= .0001f || CORNER.z < -CORNER.w) {
                clipped++;
                continue;
            }
            float x = CORNER.x / CORNER.w, y = CORNER.y / CORNER.w;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        if (clipped == 8 || w == 0 || h == 0) return false;
        int left = clipped > 0 ? 0 : Math.clamp((int) Math.floor((minX + 1) * .5f * w), 0, w);
        int bottom = clipped > 0 ? 0 : Math.clamp((int) Math.floor((minY + 1) * .5f * h), 0, h);
        int right = clipped > 0 ? w : Math.clamp((int) Math.ceil((maxX + 1) * .5f * w), 0, w);
        int top = clipped > 0 ? h : Math.clamp((int) Math.ceil((maxY + 1) * .5f * h), 0, h);
        if (left >= right || bottom >= top) return false;
        shader.safeGetUniform("CoronaClip").set(2f * left / w - 1, 2f * bottom / h - 1,
                2f * right / w - 1, 2f * top / h - 1);
        left += VIEWPORT[0];
        right += VIEWPORT[0];
        bottom += VIEWPORT[1];
        top += VIEWPORT[1];
        try (var sample = StarLifterProfile.begin("CoronaDepthCopy", true)) {
            int texture = CoronaDepth.copy(left, bottom, right, top);
            shader.setSampler("CoronaSceneDepth", texture);
            shader.safeGetUniform("CoronaDepthInfo").set((float) left, (float) bottom, texture == 0 ? 0f : 1f);
            if (texture != 0) {
                StarLifterProfile.framebuffer(sample);
                StarLifterProfile.backgroundStorage(sample, ((right - left + 63) & ~63) * (long) ((top - bottom + 63) & ~63) * 4);
            }
        }
        return true;
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    private static void setGroups(ShaderInstance shader, String[] group, float[] values) {
        for (int i = 0; i < group.length; i++) {
            int j = i * 4;
            shader.safeGetUniform(group[i]).set(values[j], values[j + 1], values[j + 2], values[j + 3]);
        }
    }

    private static String[] names(String base, int length) {
        var names = new String[length];
        for (int i = 0; i < length; i++) names[i] = base + i;
        return names;
    }
}
