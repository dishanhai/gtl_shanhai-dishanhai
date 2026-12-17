package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;

/** Each complete plate, including the separately drawn lining, travels in one local frame. */
final class MillenniumAssembly {
    private MillenniumAssembly() {}

    // 73 is coprime to 256. Reverse the mesh seed without touching its material animation.
    static MillenniumMesh.Sink plates(MillenniumMesh.Sink out) {
        int[] azimuth = new int[256], distance = new int[256];
        int index = 0;
        for (var panel : MillenniumGeometry.LAYERS.getFirst().panels()) {
            var n = panel.normal();
            int seed = index++ * 73 & 255;
            azimuth[seed] = (int) Math.round(Math.atan2(n.z(), n.x()) * 256 / Math.PI);
            distance[seed] = (int) Math.round(Math.acos(-n.y()) * 512 / Math.PI);
        }
        // UVs are confined to [-1,1]. The integer lane is exact in a float and unwrapped before interpolation.
        return (x, y, z, u, v, layer, material, seed, edge, color) -> {
            if (layer < 4) {
                u += 4 * azimuth[seed];
                v += 4 * distance[seed];
            }
            out.put(x, y, z, u, v, layer, material, seed, edge, color);
        };
    }

    static void ring(MillenniumMesh.Sink out, MillenniumRing.Piece piece) {
        var center = piece.center();
        int bay = (int) Math.round(Math.atan2(-center.z, center.x) * 256 / Math.TAU) & 255;
        MillenniumMesh.emitRing(indexed(out, bay), piece);
    }

    static MillenniumMesh.Sink indexed(MillenniumMesh.Sink out, int index) {
        return (x, y, z, u, v, layer, material, seed, edge, color) ->
                out.put(x, y, z, u, v, layer, material, index, edge, color);
    }
}
