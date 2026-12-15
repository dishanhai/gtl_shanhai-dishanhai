package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Matrix4f;

/** 掩体星环。两座透明球壳及其引流轨道只进入光效批次，不参与碰撞和设备逻辑。 */
final class MillenniumShelter {
    static final int PERIOD = 1200;
    // The closed shell sweeps out r=121. The inner girder starts just beyond r=125.1.
    static final float ORBIT = 123.05f, RADIUS = 1.40f, ENVELOPE = 2f;
    static final float GUIDE_OFFSET = 1.64f, GUIDE_WIDTH = .30f;
    static final float INCLINATION = (float) (Math.PI / 4);
    static final int LAYER = 9, SHIELD = 17, SCATTER = 18, ARC = 19, BELT = 21;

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
            // Two smaller latitude rings clear even the closed side of the 120-block shell.
            ribbon(out, side, BELT, 192, 116, side == 0 ? 53 : -53, 1.62f);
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
                    out.put(x * scale, y * scale, z * scale, RADIUS, 0, LAYER, material, side, 255, 0);
                }
            }
        }
    }
}
