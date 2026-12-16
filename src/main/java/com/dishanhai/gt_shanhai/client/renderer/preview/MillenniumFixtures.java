package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Static, local-space decoration geometry. No hulls or block entities are registered for these models. */
final class MillenniumFixtures {
    // Encloses a fully deployed wing at r=150, including the outer corners and vertical offset.
    static final int EXTENT = 188;

    // Red 0..4 are reserved by MillenniumRing.Part. The green channel selects the surface finish.
    // Blue identifies an instance within its group. See millennium_ring.vsh and millennium_ring.fsh.
    enum Kind {
        TOWER, COIL, HINGE, WING, PIPE, DRONE, BEACON, GIRDER;
        int layer() { return 5 + ordinal(); }
    }
    enum Paint {
        ARMOR, SILVER, INSET, VIOLET, CORE, COPPER, FIN, HEAT, ICE, GLASS, AMBER, FLOW, SCAN, RAY, RED, WHITE, PLASMA,
        GIRDER_PLATE, DECK, LATITUDE_DECK, LATITUDE_BEVEL, LATITUDE_WALL
    }

    private MillenniumFixtures() {}

    static void emit(MillenniumMesh.Sink out, boolean detail) {
        MillenniumRelays.emit(out, detail);
        MillenniumFleet.emit(out, detail);
        MillenniumConduit.emit(out, detail);
        MillenniumGirders.emit(new Model(out, Kind.GIRDER, 0), detail);
    }

    static boolean detailed(double x, double y, double z) {
        double distance = Math.hypot(x, z) - 148;
        return distance * distance + y * y < 104 * 104;
    }

    /** Reduce the clock before converting to float so long-running installations keep their phase. */
    static float phase(double tick, boolean reduced) {
        return reduced ? 0 : (float) (Math.TAU * (tick % 1800) / 1800);
    }

    record Model(MillenniumMesh.Sink out, Kind kind, int index) {
        void vertex(Paint paint, Vector3fc p, float u, float v) {
            out.put(p.x(), p.y(), p.z(), u, v, kind.layer(), paint.ordinal(), index, 255, 0);
        }

        void tri(Paint paint, Vector3fc a, Vector3fc b, Vector3fc c) {
            vertex(paint, a, 0, 0);
            vertex(paint, b, 1, 0);
            vertex(paint, c, 1, 1);
        }

        void quad(Paint paint, Vector3fc a, Vector3fc b, Vector3fc c, Vector3fc d) {
            tri(paint, a, b, c);
            vertex(paint, a, 0, 0);
            vertex(paint, c, 1, 1);
            vertex(paint, d, 0, 1);
        }

        void box(Paint paint, double x, double y, double z, double sx, double sy, double sz) {
            var a = new Vector3f((float) x, (float) y, (float) (z - sz * .5));
            var b = new Vector3f((float) x, (float) y, (float) (z + sz * .5));
            prism(paint, a, b, new Vector3f((float) sx * .5f, 0, 0), new Vector3f(0, (float) sy * .5f, 0));
        }

        void beam(Paint paint, double x1, double y1, double z1, double x2, double y2, double z2,
                  double width, double depth) {
            var a = new Vector3f((float) x1, (float) y1, (float) z1);
            var b = new Vector3f((float) x2, (float) y2, (float) z2);
            var axis = new Vector3f(b).sub(a).normalize();
            var u = Math.abs(axis.y) < .98f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
            u.cross(axis).normalize((float) width * .5f);
            prism(paint, a, b, u, axis.cross(u).normalize((float) depth * .5f));
        }

        private void prism(Paint paint, Vector3fc a, Vector3fc b, Vector3fc u, Vector3fc v) {
            var a0 = new Vector3f(a).sub(u).sub(v);
            var a1 = new Vector3f(a).add(u).sub(v);
            var a2 = new Vector3f(a).add(u).add(v);
            var a3 = new Vector3f(a).sub(u).add(v);
            var b0 = new Vector3f(b).sub(u).sub(v);
            var b1 = new Vector3f(b).add(u).sub(v);
            var b2 = new Vector3f(b).add(u).add(v);
            var b3 = new Vector3f(b).sub(u).add(v);
            quad(paint, a0, a3, a2, a1);
            quad(paint, b0, b1, b2, b3);
            quad(paint, a0, a1, b1, b0);
            quad(paint, a1, a2, b2, b1);
            quad(paint, a2, a3, b3, b2);
            quad(paint, a3, a0, b0, b3);
        }
    }
}
