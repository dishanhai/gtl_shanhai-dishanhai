package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.*;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** 两道交错斜环。甲带取自实体接触面，分段导光条与跨接架仅作装饰。 */
final class MillenniumOrbitMesh {
    private MillenniumOrbitMesh() {}

    static void emit(MillenniumMesh.Sink out, int ring) {
        var belt = MillenniumOrbit.belt(ring);
        int part = 13 + ring;
        for (int i = 0; i < belt.size(); i++) {
            int index = i;
            MillenniumMesh.emitRing((x, y, z, u, v, layer, face, seed, edge, color) ->
                    out.put(x, y, z, u, v, part, face, index, edge, color), belt.get(i));
        }
        double radius = MillenniumOrbit.radius(ring);
        for (int i = 0; i < 36; i++) {
            double angle = Math.TAU * i / 36, c = Math.cos(angle), s = Math.sin(angle);
            var model = new Model((x, y, z, u, v, layer, paint, index, edge, color) ->
                    out.put((x + radius) * c + z * s, y, z * c - (x + radius) * s,
                            u, v, part, 4 + paint, index, edge, 0xff7981a9), Kind.GIRDER, i);
            boolean junction = i % 3 == 0;
            double reach = radius * .079;
            for (int side = -1; side <= 1; side += 2) {
                double x = side * 5.48;
                model.beam(INSET, x, 0, -reach, x, 0, reach, 1.36, 3.13);
                model.beam(ICE, x, 1.62, -reach * .9, x, 1.62, reach * .9, .87, .25);
                if (!junction) {
                    model.beam(side < 0 ? ARMOR : SILVER, -5.4, 1.24, side * 7, 5.4, 1.24, 0, 1.15, .48);
                }
            }
            if (junction) {
                model.box(SILVER, 0, .16, 0, MillenniumOrbit.HALF_WIDTH * 2, 4.2, 8.7);
                model.box(ARMOR, 0, 2.55, 0, 10.6, .96, 7.7);
                model.beam(COPPER, -6, 2.3, -3.1, 6, 3.24, 3.1, 1.42, .8);
                model.box(ICE, 0, 3.72, 0, 8.12, .58, 1.26);
            }
        }
    }
}
