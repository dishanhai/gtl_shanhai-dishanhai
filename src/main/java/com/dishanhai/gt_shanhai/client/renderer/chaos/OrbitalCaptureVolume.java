// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Path;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology.Kind.MATTER_CAPTURE_INTAKE;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;

/** Ray-integrated capture medium constrained by the certified intake paths. */
final class OrbitalCaptureVolume {
    private static final int SAMPLES = 192;
    private static final Matrix4f CLIP = new Matrix4f(), INVERSE = new Matrix4f();
    private static final int[] TEXTURES = new int[2];
    private static final int[] STEPS = {38, 26, 19, 15, 12};
    private static ShaderInstance shader;
    private static int texture;

    static void shader(ShaderInstance loaded) { shader = loaded; }

    private record Intake(Path path, Vec3 start, Vec3 axis, double reach, double radius, double taper, AABB bounds) {
        static Intake from(Path path) {
            Vec3 start = path.points().getFirst(), end = path.points().getLast();
            Vec3 axis = path.normal().scale(-1);
            double reach = end.subtract(start).dot(axis);
            double taper = path.clearance(0) / reach;
            double radius = 0, distance = 0;
            Vec3 previous = start;
            for (Vec3 point : path.points()) {
                distance += point.distanceTo(previous);
                Vec3 offset = point.subtract(start);
                double station = offset.dot(axis);
                double lateral = offset.subtract(axis.scale(station)).length();
                radius = Math.max(radius, path.clearance(distance) + lateral + station * taper);
                previous = point;
            }
            radius += .4;
            AABB bounds = new AABB(start, end).inflate(Math.abs(axis.z) * radius + .5,
                    radius + .5, Math.abs(axis.x) * radius + .5);
            return new Intake(path, start, axis, reach, radius, taper, bounds);
        }
    }

    private static final class Intakes {
        static final List<Intake> PATHS = OrbitalEffectTopology.get().paths(MATTER_CAPTURE_INTAKE).stream()
                .map(Intake::from).toList();
    }

    static void draw(RenderTarget target, Matrix4f pose, OrbitalRenderer.View view, VisualState receipt,
                     double time, float strength, boolean diagnostic) {
        if (shader == null || receipt.captureWorkingMask() == 0) return;
        var paths = Intakes.PATHS;
        boolean linear = OrbitalHdr.active();
        int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        for (int i = 0; i < TEXTURES.length; i++) {
            RenderSystem.activeTexture(GL_TEXTURE0 + i);
            TEXTURES[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
        }
        RenderSystem.activeTexture(GL_TEXTURE0);
        try (var profile = StarLifterProfile.begin("Chaos.MatterCaptureVolume", true)) {
            CLIP.set(RenderSystem.getProjectionMatrix()).mul(pose);
            INVERSE.set(CLIP).invert();
            for (int row = 0; row < paths.size(); row++) {
                Intake intake = paths.get(row);
                Path path = intake.path();
                if ((receipt.captureWorkingMask() & (1 << path.index())) == 0) continue;
                int detail = view.detail(intake.bounds(), 440, 42);
                if (detail > 4) continue;
                var region = OrbitalUniverse.ScreenRegion.project(CLIP, intake.bounds(), target);
                if (!region.visible() || !region.sampleDepth(target, shader, linear)) continue;
                if (texture == 0) {
                    texture = upload(paths);
                    StarLifterProfile.draw(profile, 0, 0, paths.size() * SAMPLES * 32);
                }
                Vec3 entry = intake.start(), axis = intake.axis();
                region.configure(target, shader, CLIP, INVERSE);
                shader.setSampler("Clearance", texture);
                shader.safeGetUniform("Intake").set((float) entry.x, (float) entry.y, (float) entry.z, (float) intake.reach());
                shader.safeGetUniform("Axis").set((float) axis.x, (float) axis.y, (float) axis.z, (float) intake.radius());
                shader.safeGetUniform("Taper").set((float) intake.taper());
                shader.safeGetUniform("Activity").set((float) (time % 18000), strength, receipt.load() / 100f, STEPS[detail]);
                shader.safeGetUniform("PathRow").set(row);
                shader.safeGetUniform("Diagnostic").set(diagnostic ? 1 : 0);
                shader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
                OrbitalUniverse.drawFieldQuad(shader, true);
                StarLifterProfile.draw(profile, 1, 4, 0);
                StarLifterProfile.effectCounts(profile, 1, 0);
            }
        } finally {
            for (int i = 0; i < TEXTURES.length; i++) {
                RenderSystem.activeTexture(GL_TEXTURE0 + i);
                RenderSystem.bindTexture(TEXTURES[i]);
            }
            RenderSystem.activeTexture(activeTexture);
        }
    }

    private static int upload(List<Intake> paths) {
        var image = MemoryUtil.memAllocFloat(paths.size() * SAMPLES * 8);
        int name = GlStateManager._genTexture();
        try (var ignored = new TextureUnpack2D()) {
            for (Intake intake : paths) {
                Path path = intake.path();
                var points = path.points();
                Vec3 entry = intake.start(), axis = intake.axis();
                double reach = intake.reach();
                int segment = 1;
                double distance = 0;
                for (int i = 0; i < SAMPLES; i++) {
                    double station = reach * i / (SAMPLES - 1);
                    while (segment < points.size() - 1 && points.get(segment).subtract(entry).dot(axis) < station) {
                        distance += points.get(segment).distanceTo(points.get(segment - 1));
                        segment++;
                    }
                    Vec3 a = points.get(segment - 1), b = points.get(segment);
                    double along = (station - a.subtract(entry).dot(axis)) / b.subtract(a).dot(axis);
                    Vec3 center = a.lerp(b, along).subtract(entry).subtract(axis.scale(station));
                    double aperture = path.clearance(distance + a.distanceTo(b) * along);
                    // Reserve clearance for the resampled center and the shader's linear interpolation.
                    image.put((float) center.x).put((float) center.y).put((float) center.z)
                            .put((float) Math.max(0, aperture - reach / (SAMPLES - 1)));
                }
                // Static frames for the three braided currents. The shader adds the shared time rotation.
                for (int i = 0; i < SAMPLES; i++) {
                    double s = (double) i / (SAMPLES - 1);
                    double turn = 2 * Math.PI * (s * (.68 + .91 * s) + path.index() * .071);
                    double radial = 2 * Math.PI * 1.55 * s;
                    image.put((float) Math.cos(turn)).put((float) Math.sin(turn))
                            .put((float) Math.sin(radial)).put((float) Math.cos(radial));
                }
            }
            RenderSystem.bindTexture(name);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, SAMPLES, paths.size() * 2, 0, GL_RGBA, GL_FLOAT, image.flip());
        } finally {
            MemoryUtil.memFree(image);
        }
        return name;
    }

    static void close() {
        if (texture != 0) GlStateManager._deleteTexture(texture);
        texture = 0;
    }
}
