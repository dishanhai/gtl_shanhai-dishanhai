package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import org.joml.Matrix4f;

/** 掩体星环。两座透明球壳及其引流轨道只进入光效批次，不参与碰撞和设备逻辑。 */
final class MillenniumShelter {
    static final int PERIOD = 1200;
    // The closed shell sweeps out r=121. The inner girder starts just beyond r=125.1.
    static final float ORBIT = 123.05f, RADIUS = 1.40f, ENVELOPE = 2f;
    static final float GUIDE_OFFSET = 1.64f, GUIDE_WIDTH = .30f;
    static final float INCLINATION = (float) (Math.PI / 4);
    static final int LAYER = 9, SHIELD = 17, SCATTER = 18, ARC = 19;

    private MillenniumShelter() {}

    static Matrix4f orbit(Matrix4f heading, double tick) {
        // Tilt the entire orbit in the controller frame. The nodes stay between wing
        // stations at +/-Z, even when the installation changes its heading.
        double angle = Math.TAU * (tick % PERIOD) / PERIOD;
        return heading.rotateZ(-INCLINATION)
                .rotateTowards((float) Math.cos(angle), 0, -(float) Math.sin(angle), 0, 1, 0)
                .translate(ORBIT, 0, 0);
    }

    static void emit(MillenniumMesh.Sink out) {
        for (int side : new int[]{0, 255}) {
            shell(out, side, SHIELD, 10, RADIUS);
            shell(out, side, SCATTER, 6, ENVELOPE);
            // Opposite halves share endpoints. Each shield sits at t=.5 between the guides.
            ribbon(out, side, ARC, 96, ORBIT, -GUIDE_OFFSET, GUIDE_WIDTH);
            ribbon(out, side, ARC + 1, 96, ORBIT, GUIDE_OFFSET, GUIDE_WIDTH);
        }
    }

    /** 光笼隔离层、六个投射口与上半球的蒸汽。共用已有透明批次。 */
    static void emitBarrier(MillenniumMesh.Sink out) {
        float radius = MillenniumGeometry.CAGE_RADIUS;
        shell(out, 0, 21, 18, radius);
        for (int axis = 0; axis < 6; axis++) {
            // Three narrow cores tie the lens to the shield. A return line connects
            // each claw to a separate pad on the optical collar.
            for (int i = 0; i < 3; i++) {
                double angle = Math.TAU * i / 3;
                conduit(out, axis, angle, 0, .14, .28, .50, .031);
                conduit(out, axis, angle, 1, 1.65, 1.12, .47, .047);
            }
        }
        // Even coverage on the horizontal catchment disc, so grazing rain thins toward the equator.
        int count = 576;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.399963229728653;
            double r = radius * Math.sqrt((i + .5) / count);
            double y = Math.sqrt(radius * radius - r * r);
            for (int j = 0; j < 4; j++) {
                out.put(r * Math.cos(angle), y, r * Math.sin(angle),
                        j == 1 || j == 2 ? 1 : -1, j < 2 ? -1 : 1, 10, 22, i * 73 & 255, i * 137 & 255, 0);
            }
        }
    }

    private static void conduit(MillenniumMesh.Sink out, int axis, double angle, int branch,
                                double start, double stop, double lens, double width) {
        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 4; j++) {
                double a = Math.TAU * (i + (j == 1 || j == 2 ? 1 : 0)) / 8;
                double r = j < 2 ? stop : start;
                // Seat the entire tube below the innermost chord of the faceted field, even as it rotates.
                double z = j < 2 ? Math.sqrt(MillenniumGeometry.CAGE_RADIUS * MillenniumGeometry.CAGE_RADIUS - r*r) - .09
                        : MillenniumGeometry.CAGE_RADIUS + lens;
                out.put(r * Math.cos(angle) + width * Math.cos(a), r * Math.sin(angle) + width * Math.sin(a), z,
                        branch, j < 2 ? 0 : 1, 10, 27, axis, 255, 0);
            }
        }
    }

    private static void ribbon(MillenniumMesh.Sink out, int side, int material, int steps,
                               float radius, float offset, float width) {
        for (int i = 0; i < steps; i++) {
            for (int corner = 0; corner < 4; corner++) {
                float t = (i + (corner == 1 || corner == 2 ? 1 : 0)) / (float) steps;
                out.put(radius, offset, width, t, corner < 2 ? -1 : 1, LAYER, material, side, 255, 0);
            }
        }
    }

    // Spherified cube faces keep outward winding across all twelve seams without pole triangles.
    private static void shell(MillenniumMesh.Sink out, int side, int material, int n, float radius) {
        for (int axis = 0; axis < 3; axis++) for (int sign = -1; sign <= 1; sign += 2) {
            for (int i = -n; i < n; i += 2) for (int j = -n; j < n; j += 2) {
                for (int corner = 0; corner < 4; corner++) {
                    int u = sign * (i + (corner == 1 || corner == 2 ? 2 : 0));
                    int v = j + (corner >= 2 ? 2 : 0);
                    int w = sign * n;
                    double scale = radius / Math.sqrt(u * u + v * v + w * w);
                    int x = axis == 0 ? w : axis == 1 ? v : u;
                    int y = axis == 0 ? u : axis == 1 ? w : v;
                    int z = axis == 0 ? v : axis == 1 ? u : w;
                    out.put(x * scale, y * scale, z * scale, material == 21 ? radius : RADIUS, 0,
                            material == 21 ? 10 : LAYER, material, side, 255, 0);
                }
            }
        }
    }
}
