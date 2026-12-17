package com.dishanhai.gt_shanhai.client.renderer.asteria;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaCycle.smooth;

final class AsteriaBeams {
    private static final int[][] SOCKETS = {{89,19,-104}, {93,96,-33}, {42,118,57}, {-33,70,114},
            {-89,-19,104}, {-93,-96,33}, {-42,-118,-57}, {33,-70,-114}};
    private static final float[][] SEAMS = {{-7,5,32}, {19,3,15}, {-6,10,-3}, {-24,-9,4}, {1,11,-12},
            {15,-11,2}, {-2,16,-13}, {10,-15,1}, {-7,26,-8}, {1,21,-20}, {0,0,0}};

    record Beam(Vector3f source, AsteriaBody.Hit hit, float weight) {}
    final Beam[] beams = new Beam[8];
    final Vector3f[] intakes = new Vector3f[2];
    final Matrix4f equator;
    final Matrix4f oblique;
    final AsteriaCycle.Frame frame;

    AsteriaBeams(AsteriaBody body, AsteriaCycle.Frame frame) {
        this.frame = frame;
        equator = new Matrix4f().rotationY(frame.yaw());
        oblique = new Matrix4f().rotation(frame.orbit(), -.70062927f, .5f, -.50903696f);
        for (int i = 0; i < 2; i++)
            intakes[i] = equator.transformPosition(new Vector3f(i == 0 ? -15 : 62, 29, i == 0 ? 98 : 77));
        if (frame.laser() <= 0) return;
        for (int i = 0; i < SOCKETS.length; i++) {
            var p = SOCKETS[i];
            var source = oblique.transformPosition(new Vector3f(p[0], p[1], p[2]));
            // Blank the low apertures as they pass the equatorial workshops.
            float weight = smooth(52, 76, Math.abs(source.y)) * frame.laser();
            if (weight > 0) beams[i] = new Beam(source, aim(body, source, i), weight);
        }
    }

    AsteriaBody.Hit aim(AsteriaBody body, Vector3f source, int id) {
        if (frame.cut() == 65535) return null;
        float u = frame.cut() / 65535f;
        int start = u < .36f ? 0 : u < .70f ? 3 : u < .90f ? 6 : 8;
        float sweep = (float) Math.sin(u * 22 + id * 2.4) * 4.2f;
        var target = SEAMS[start + (id % (start == 8 ? 2 : start == 6 ? 2 : 3))];
        var hit = body.first(source, target[0] + sweep, target[1] + sweep * .48f, target[2], frame.cut());
        if (hit != null && hit.vein()) return hit;
        // Prefer a nearby exposed vein. Once the lode is exhausted, cut open the remaining host rock.
        for (int j = start; j < SEAMS.length; j++) {
            var aim = SEAMS[j];
            var other = body.first(source, aim[0], aim[1], aim[2], frame.cut());
            if (other == null) continue;
            if (hit == null || other.vein() && hit.point().distanceSquared(other.point()) < 64) hit = other;
            if (hit.vein() || j >= start + 2) break;
        }
        return hit;
    }
}
