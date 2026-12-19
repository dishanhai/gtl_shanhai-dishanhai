package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumPlatform.*;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumFixtures.Paint.*;

/** The fixed hoop and the walkable field share one controller-relative frame. */
final class MillenniumCradle {
    static final int PART = 19;
    static final int SECTORS = 48;
    private static final double SEAT = MillenniumGeometry.CONTROLLER_OFFSET - 2.5;
    private static final int[] COLORS = colors();

    private MillenniumCradle() {}

    static boolean visible(MillenniumConstruction build, boolean staged) {
        return !build.work().hasRingAssembly() && (!staged || build.work().target() != 5 || build.front() < .96f);
    }

    static void emit(MillenniumMesh.Sink out) {
        // Both the actual dock and its terminal mesh have bottom blocks at depths 2 and 3.
        // Seat the upper pads just inside those blocks. Nothing reaches the front hatches.
        var fixed = part(out, 255);
        fixed.box(SILVER, SEAT - .5, -6.65, 0, .98, .34, 4.96);
        fixed.box(SILVER, SEAT + .5, -6.65, 0, .98, .34, .96);
        fixed.box(ARMOR, SEAT, -7.04, 0, 2.6, .60, 5.4);
        fixed.box(INSET, SEAT, -7.49, 0, 2.25, .32, 5.08);
        fixed.box(VIOLET, SEAT + 1.32, -7.025, 0, .07, .15, 4.9);
        for (int sign : new int[]{-1, 1}) {
            fixed.box(COPPER, SEAT, -7.16, sign * 2.56, 2.72, .51, .35);
            fixed.box(ICE, SEAT + 1.4, -7.13, sign * 2.56, .11, .22, .21);
            // The aft yoke meets the inner hoop. The diagonal stays terminate on the side saddles.
            var aft = part(out, 240);
            aft.beam(SILVER, SEAT - .44, -7.2, sign * 1.28, CENTER - RX * .90, LEVEL, sign * 1.28, .54, .55);
            var side = part(out, 137);
            side.beam(ARMOR, SEAT, -7.12, sign * 2.3, CENTER, LEVEL, sign * RZ * .84, .87, .70);
            side.beam(SILVER, SEAT + .54, -7.15, sign * 2.34, CENTER + .48, LEVEL, sign * RZ * .84, .29, .44);
            side.beam(ICE, SEAT + .17, -6.89, sign * 2.52, CENTER + .18, LEVEL + .25, sign * RZ * .83, .15, .24);
        }
        for (int i = 0; i < SECTORS; i++) {
            // Mirrored rows release together, from the free rim back towards the fixed pads.
            double angle = Math.TAU * (i + .5) / SECTORS;
            var hoop = part(out, releaseRank(i + .5));
            chord(hoop, ARMOR, angle, .901, -.04, .99, .98, 1);
            // Recess the trim 0.04 blocks below the glass so the two passes never share a plane.
            double trimDepth = .16;
            chord(hoop, SILVER, angle, .943, TOP - LEVEL - .04 - trimDepth * .5, .51, trimDepth, .96);
            chord(hoop, INSET, angle, .977, -.03, .55, .65, 1);
            chord(hoop, VIOLET, angle, 1., -.025, .34, .26, .96);
            chord(hoop, ICE, angle, .838, .28, .18, .18, .97);
            chord(hoop, SILVER, angle, .916, -.53, .68, .15, .95);
            if (i % 4 == 0) {
                // The clamp is on the seam, half a sector before this chord's centre.
                var clamp = part(out, releaseRank(i));
                double a = Math.TAU * i / SECTORS;
                double x = CENTER + RX * Math.cos(a), z = RZ * Math.sin(a);
                clamp.beam(SILVER, CENTER + RX * .81 * Math.cos(a), LEVEL, RZ * .81 * Math.sin(a),
                        x, LEVEL, z, .57, 1.27);
                clamp.box(COPPER, x, LEVEL, z, .68, 1.10, .68);
                clamp.box(AMBER, x, LEVEL + .06, z, .74, .31, .74);
            }
        }
    }

    private static int releaseRank(double sector) {
        return (int) Math.round(226 * Math.min(sector, SECTORS - sector) / (SECTORS / 2.));
    }

    private static void chord(MillenniumFixtures.Model model, MillenniumFixtures.Paint finish, double a,
                              double scale, double dy, double width, double depth, double span) {
        double half = Math.PI / SECTORS * span;
        double x = RX * scale, z = RZ * scale;
        model.beam(finish, CENTER + x * Math.cos(a - half), LEVEL + dy, z * Math.sin(a - half),
                CENTER + x * Math.cos(a + half), LEVEL + dy, z * Math.sin(a + half), width, depth);
    }

    private static MillenniumFixtures.Model part(MillenniumMesh.Sink target, int rank) {
        return new MillenniumFixtures.Model((x, y, z, u, v, ignored, paint, index, edge, fallback) ->
                target.put(x, y, z, u, v, PART, paint, index, edge, COLORS[paint]), MillenniumFixtures.Kind.GIRDER, rank);
    }

    private static int[] colors() {
        int[] palette = new int[MillenniumFixtures.Paint.values().length];
        java.util.Arrays.fill(palette, 0xff3b4862);
        palette[SILVER.ordinal()] = 0xff9db5d8;
        palette[INSET.ordinal()] = 0xff171c32;
        palette[ICE.ordinal()] = 0xff86e5ff;
        palette[VIOLET.ordinal()] = 0xffb596ff;
        palette[COPPER.ordinal()] = 0xffaf693c;
        palette[AMBER.ordinal()] = 0xffffc967;
        return palette;
    }
}
