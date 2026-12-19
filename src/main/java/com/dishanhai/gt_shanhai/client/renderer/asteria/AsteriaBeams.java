package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaRotation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaCycle.smooth;

final class AsteriaBeams {
    private static final int[][] SOCKETS = {{89,19,-104}, {93,96,-33}, {42,118,57}, {-33,70,114},
            {-89,-19,104}, {-93,-96,33}, {-42,-118,-57}, {33,-70,-114}};
    private static final float[][] SEAMS = {{-7,5,32}, {19,3,15}, {-6,10,-3}, {-24,-9,4}, {1,11,-12},
            {15,-11,2}, {-2,16,-13}, {10,-15,1}, {-7,26,-8}, {1,21,-20}};

    record Beam(Vector3f source, AsteriaBody.Hit hit, float weight) {}
    final Beam[] beams = new Beam[8];
    final Vector3f[] intakes = new Vector3f[2];
    final Matrix4f equator;
    final Matrix4f oblique;
    final AsteriaCycle.Frame frame;

    AsteriaBeams(AsteriaBody body, AsteriaCycle.Frame frame) {
        this.frame = frame;
        equator = new Matrix4f().rotationY(frame.yaw());
        oblique = AsteriaRotation.oblique(frame.orbit());
        for (int i = 0; i < 2; i++)
            intakes[i] = equator.transformPosition(new Vector3f(i == 0 ? -15 : 62, 29, i == 0 ? 98 : 77));
        if (frame.laser() <= 0) return;
        for (int i = 0; i < SOCKETS.length; i++) {
            var p = SOCKETS[i];
            var source = oblique.transformPosition(new Vector3f(p[0], p[1], p[2]));
            // Blank the low apertures as they pass the equatorial workshops.
            float weight = smooth(52, 76, Math.abs(source.y)) * frame.laser() * (1 + .32f * frame.parallel());
            if (weight > 0) beams[i] = new Beam(source, aim(body, source, i), weight);
        }
    }

    AsteriaBody.Hit aim(AsteriaBody body, Vector3f source, int id) {
        if (frame.cut() == 65535) return null;
        float u = frame.cut() / 65535f;
        // Slew each head independently. Interpolate the intended ray, never its
        // contact point: the latter would let the beam end inside or above rock.
        float lead = u + .012f * (id % 4);
        var a = SEAMS[id % 3];
        var b = SEAMS[3 + id % 3];
        var c = SEAMS[6 + id % 2];
        var d = SEAMS[8 + id % 2];
        float ab = smooth(.25f, .43f, lead), bc = smooth(.55f, .75f, lead), cd = smooth(.80f, .93f, lead);
        float sweep = (float) Math.sin(u * 22 + id * 2.4) * (1 - cd);
        float x = slew(a[0], b[0], c[0], d[0], ab, bc, cd) + sweep;
        float y = slew(a[1], b[1], c[1], d[1], ab, bc, cd) + sweep * .48f;
        float z = slew(a[2], b[2], c[2], d[2], ab, bc, cd);
        var hit = body.first(source, x, y, z, frame.cut());
        if (hit != null && hit.vein()) return hit;
        // Prefer exposed ore within three blocks. Pull inwards after clearing an
        // edge, all the way to the core if necessary: it survives to the last cut.
        for (int i = 1; i <= (hit == null ? 4 : 2); i++) {
            float scale = 1 - i * .25f;
            var other = body.first(source, x * scale, y * scale, z * scale, frame.cut());
            if (other != null && (hit == null || other.vein() && hit.point().distanceSquared(other.point()) < 9))
                return other;
        }
        return hit;
    }

    private static float slew(float a, float b, float c, float d, float ab, float bc, float cd) {
        // Aim part-way from the core towards the seam. Aiming at the far edge
        // instead creates grazing rays that skip across large exposed cavities.
        return .2f * (a + ab * (b - a) + bc * (c - b) + cd * (d - c));
    }
}
