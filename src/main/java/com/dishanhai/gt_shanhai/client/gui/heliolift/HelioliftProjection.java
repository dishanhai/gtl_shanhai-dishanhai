package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** One frame's shared projection for the preview mesh and its diagnostic markers. */
final class HelioliftProjection {
    // HLL1 numbers the equator first and the poles last. In the study the equatorial
    // plane is YZ. Match opposite pairs, including the two compressors at +/-X.
    private static final int[] SIX = {4, 0, 5, 1, 7, 6}, EIGHT = {4, 0, 3, 5, 1, 2, 7, 6};
    private static final double D = Math.sqrt(.5);
    private static final double[][] AXES = {{0,D,D}, {0,-D,-D}, {0,D,-D}, {0,-D,D},
            {0,1,0}, {0,-1,0}, {1,0,0}, {-1,0,0}};
    private final Matrix4f rotation = new Matrix4f();
    private float cx, cy, pixelsPerBlock, depthPerBlock;
    private HelioliftLens lens;
    private int left, top, width, height;

    static int outlet(int count, int channel) {
        if ((count != 6 && count != 8) || channel < 0 || channel >= count) return -1;
        return (count == 6 ? SIX : EIGHT)[channel];
    }

    static int lights(int count, int channels) {
        int enabled = 0;
        for (int i = 0; i < count; i++) {
            if ((channels & (1 << i)) != 0) enabled |= 1 << outlet(count, i);
        }
        return enabled;
    }

    void observe(HelioliftDesk desk, HelioliftLens camera) {
        lens = camera;
        left = desk.getViewportX();
        top = desk.getHead();
        width = desk.getSplit() - left;
        height = desk.getDock() - top;
    }

    /** A point along the corresponding light path. Never substitute it for a surveyed block offset. */
    Vector3f path(HelioliftLayout layout, int channel, BlockPos relative) {
        if (lens == null) return project(relative);
        var beam = layout.beams().get(channel);
        var start = beam.source();
        var end = beam.sink();
        double x = end.getX() - start.getX(), y = end.getY() - start.getY(), z = end.getZ() - start.getZ();
        double along = x * (relative.getX() - start.getX()) + y * (relative.getY() - start.getY())
                + z * (relative.getZ() - start.getZ());
        double t = Math.clamp(along / (x * x + y * y + z * z), 0, 1);
        int outlet = outlet(layout.beams().size(), channel);
        var p = axis(lens, outlet, 1.163, t);
        return p.set(left + p.x * width, top + p.y * height, p.z);
    }

    static Vector3f axis(HelioliftLens lens, int outlet, double start, double t) {
        double reach = 1.115 * (outlet < 4 ? 250 : 245) / 160 - .11;
        double r = start + (reach - start) * t;
        var axis = AXES[outlet];
        return lens.project(axis[0] * r, axis[1] * r, axis[2] * r);
    }

    void update(HelioliftDesk desk, HelioliftCamera camera, int blueprintWidth) {
        lens = null;
        cx = desk.getCx();
        cy = desk.getCy();
        float unit = 1f / blueprintWidth;
        pixelsPerBlock = desk.getDiameter() * .94f * camera.getZoom() * unit;
        depthPerBlock = 150f * unit;
        rotation.rotationZ(-.27f).rotateX(camera.getPitch()).rotateY(camera.getYaw());
    }

    /** Borrowed by the model shader as its Orbit uniform until the next update. */
    Matrix4f rotation() {
        return rotation;
    }

    Matrix4f transform(Matrix4f modelView) {
        return modelView.translate(cx, cy, 100f).scale(pixelsPerBlock, -pixelsPerBlock, depthPerBlock);
    }

    /** Projects a block centre relative to the star. X/Y are GUI units, Z is rotated model depth in blocks, positive towards the viewer. */
    Vector3f project(BlockPos relative) {
        if (lens != null) throw new IllegalStateException("A block reference requires the HLL1 layout");
        var point = rotation.transformDirection(new Vector3f(relative.getX(), relative.getY(), relative.getZ()));
        point.x = cx + point.x * pixelsPerBlock;
        point.y = cy - point.y * pixelsPerBlock;
        return point;
    }
}
