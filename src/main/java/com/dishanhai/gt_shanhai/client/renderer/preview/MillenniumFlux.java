package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** World-only light geometry. Position is a direction or an unrotated socket; UV is the strip parameter. */
public final class MillenniumFlux {
    static final int ARCH = 9, FEED = 10, LENS = 11, TRACK = 12, HARVEST = 16;
    private static final int LOOPS = 14;

    private MillenniumFlux() {}

    /** Keep the eight capture paths in the same frame as their actual orbiting receivers. */
    public static void emitHarvest(MillenniumMesh.Sink out) {
        for (int i = 0; i < MillenniumSwarm.LEADS; i++) {
            ribbon(out, MillenniumSwarm.leadCenter(i), HARVEST, MillenniumSwarm.leadSeed(i), 20);
        }
    }

    /** Called once per shader reload, in the same additive QUADS batch as the star's halo. */
    public static void emit(MillenniumMesh.Sink out) {
        // Evenly spaced magnetic regions. The two roots of each loop sit below the photosphere.
        for (int i = 0; i < LOOPS; i++) {
            double y = (i + .5) * 2 / LOOPS - 1;
            double a = i * 2.399963229728653;
            double r = Math.sqrt(1 - y * y);
            var axis = new Vector3f((float) (r * Math.cos(a)), (float) y, (float) (r * Math.sin(a)));
            ribbon(out, axis, ARCH, (i * 97 + 29) & 255, 32);
        }
        // Use real panel rear centres. The same layer matrices drive the mesh and its attachments.
        int index = 0;
        for (int layer = 0; layer < MillenniumGeometry.LAYERS.size(); layer++) {
            for (var plate : MillenniumGeometry.LAYERS.get(layer).panels()) {
                if (!plate.hub()) continue;
                var back = plate.center().fma(-plate.thickness(), plate.normal());
                int seed = index++ * 73 & 255;
                if (layer == 3) ribbon(out, back, FEED, seed, 40);
                // Alpha is available for the real face separation, in hundredths of a block.
                int depth = Math.round(plate.thickness() * 100);
                vertex(out, back, -1, -1, layer, LENS, seed, depth);
                vertex(out, back,  1, -1, layer, LENS, seed, depth);
                vertex(out, back,  1,  1, layer, LENS, seed, depth);
                vertex(out, back, -1,  1, layer, LENS, seed, depth);
            }
        }
        // End both guides at the fixed clamps. Keep the controller approach clear.
        var rail = MillenniumRing.ROTOR.stream().filter(p -> p.part() == MillenniumRing.Part.RAIL)
                .findFirst().orElseThrow();
        float radius = rail.center().length();
        for (int side : new int[]{-1, 1}) {
            var anchor = new Vector3f(radius, side * (rail.height() * .5f + .27f), 0);
            ribbon(out, anchor, TRACK, 0, 240);
        }
    }

    private static void ribbon(MillenniumMesh.Sink out, Vector3fc anchor, int type, int seed, int segments) {
        for (int i = 0; i < segments; i++) {
            float a = (float) i / segments, b = (float) (i + 1) / segments;
            vertex(out, anchor, a, -1, 7, type, seed, 255);
            vertex(out, anchor, b, -1, 7, type, seed, 255);
            vertex(out, anchor, b,  1, 7, type, seed, 255);
            vertex(out, anchor, a,  1, 7, type, seed, 255);
        }
    }

    private static void vertex(MillenniumMesh.Sink out, Vector3fc anchor, float u, float v,
                               int layer, int type, int seed, int depth) {
        out.put(anchor.x(), anchor.y(), anchor.z(), u, v, layer, type, seed, depth, 0);
    }
}
