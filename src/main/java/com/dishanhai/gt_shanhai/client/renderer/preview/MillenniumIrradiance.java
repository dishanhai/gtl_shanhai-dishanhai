package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** One column per installation in the world composite. Bound the per-pixel cost to four nearby sites. */
final class MillenniumIrradiance {
    static final int REACH = 208;
    private final double[] distances = new double[4];
    final Matrix4f centers = new Matrix4f(), tracks = new Matrix4f(), axes = new Matrix4f();
    private final Matrix4f scratch = new Matrix4f();
    private final Vector4f column = new Vector4f();
    private int count;

    void clear() {
        count = 0;
    }

    int count() {
        return count;
    }

    void add(MillenniumWorld.Installation site, Vec3 offset, double tick, boolean reduced) {
        double distance = offset.lengthSqr();
        int i = count;
        if (count == distances.length) {
            i = 0;
            for (int n = 1; n < count; n++) if (distances[n] > distances[i]) i = n;
            if (distance >= distances[i]) return;
        } else count++;
        distances[i] = distance;
        var work = site.work();
        centers.setColumn(i, column.set((float) offset.x, (float) offset.y, (float) offset.z, work.grade()));
        tracks.setColumn(i, column.set(site.front().getStepX(), site.front().getStepZ(),
                reduced ? -1f : MillenniumConduit.sweep(tick), work.forming()));
        var outer = MillenniumGeometry.LAYERS.getFirst();
        scratch.rotationY((float) Math.toRadians(site.heading())).rotate(outer.orientation(tick));
        axes.setColumn(i, column.set(scratch.m10(), scratch.m11(), scratch.m12(), MillenniumConstruction.profile(work)));
    }

    void bind(ShaderInstance pass, StarLifterRenderer.WorldView view, MillenniumLight lighting) {
        if (pass.getUniform("LightCount") == null) return;
        var pose = view.pose().last().pose();
        // Keep all coordinates relative to the camera, even at the world border.
        scratch.set(view.projection()).mul(pose).invert();
        boolean valid = count != 0 && scratch.isFinite();
        pass.safeGetUniform("LightCount").set(valid ? count : 0);
        if (!valid) return;
        pass.safeGetUniform("ClipToWorld").set(scratch);
        pass.safeGetUniform("LightCenters").set(centers);
        pass.safeGetUniform("LightTracks").set(tracks);
        pass.safeGetUniform("LightAxes").set(axes);
        pass.safeGetUniform("LightFog").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(), lighting.sun().w);
        // Reflection rays use eye space. Convert the same probe to camera-relative world axes once.
        lighting.bindEnvironment(pass, lighting.probe() == null ? null : scratch.set(lighting.probe()).mul(pose));
    }
}
