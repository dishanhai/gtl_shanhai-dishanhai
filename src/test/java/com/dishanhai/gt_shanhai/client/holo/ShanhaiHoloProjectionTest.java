package com.dishanhai.gt_shanhai.client.holo;

import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuAnim.*;
import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuTuning.BLOCKS_PER_BU;
import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuTuning.HEIGHT_OFFSET_FROM_EYE;
import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloSurroundTuning.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class ShanhaiHoloProjectionTest {
    @Test
    void defaultViewSeparatesEveryRowAndColumnEvenAtTheMinimumWindow() {
        // At 70° vertical FOV, 320 x 240 has both the tightest aspect and the fewest pixels.
        // Project the four corners, including yaw/pitch and the real eye offset.
        double lens = 120 / Math.tan(Math.toRadians(35));
        for (int step = 4; step <= 40; step++) {
            float d = step / 5f;
            for (String layout : new String[]{"row", "column", "panel"}) {
                var boards = layout.equals("panel")
                        ? ShanhaiHoloMenuPanel.rows(d) : ShanhaiHoloMenuLayout.boardsOf(layout, d);
                double previous = Double.NEGATIVE_INFINITY;
                for (var board : boards) {
                    double ax = Math.toRadians(board.rotX()), ay = Math.toRadians(board.rotY());
                    double start = Double.POSITIVE_INFINITY, end = Double.NEGATIVE_INFINITY;
                    double unit = BLOCKS_PER_BU * board.scale();
                    for (int k = 0; k < 4; k++) {
                        double u = board.widthBu() * unit * ((k & 1) - .5);
                        double v = board.heightBu() * unit * ((k >> 1) - .5);
                        double depth = d - board.z() + u * Math.sin(ay) - v * Math.sin(ax);
                        assertTrue(depth > 0);
                        double x = (board.x() + u * Math.cos(ay)) * lens / depth;
                        double y = (board.y() + HEIGHT_OFFSET_FROM_EYE + v * Math.cos(ax)) * lens / depth;
                        assertTrue(Math.abs(x) < 160 && Math.abs(y) < 120);
                        double along = layout.equals("row") ? x : -y;
                        start = Math.min(start, along);
                        end = Math.max(end, along);
                    }
                    assertTrue(start - previous >= 3);
                    previous = end;
                }
            }
        }
    }

    @Test
    void windingAndMaskDimensionsFollowTheBoardRatherThanTheOldUniformSize() {
        var ring = ShanhaiHoloMenuLayout.boardsOf("ring", .8f);
        for (var b : ring) {
            double theta = Math.toRadians(b.rotY());
            double facing = -(b.x() * Math.sin(theta) + b.z() * Math.cos(theta));
            assertEquals(Math.hypot(b.x(), b.z()), facing, .00001);
            assertEquals(136f, b.heightBu());
        }
        var plates = ShanhaiHoloMenuLayout.boardsOf("row", 2.8f);
        assertTrue(plates[0].widthBu() < plates[0].heightBu());
        assertSame(plates, ShanhaiHoloMenuLayout.boardsOf("row", 2.8f));
        assertNotSame(plates, ShanhaiHoloMenuLayout.boardsOf("row", 3f));
        assertTrue(ShanhaiHoloMenuLayout.arcError() < .00001f);
        assertTrue(ShanhaiHoloMenuLayout.arcError(2.8f, 2f) > .05f);
    }

    @Test
    void reversalsPreserveTheCurrentTransformAndReducedMotionHasNoTail() {
        try {
            for (long elapsed : new long[]{87_500_000L, 175_000_000L, 262_500_000L}) {
                resetScene();
                long t = 1_000_000_000L;
                frame(true, t, false);
                assertTrue(hidden());
                frame(true, t += elapsed / 2, false);
                frame(true, t += elapsed / 2, false);
                assertTrue(animating());
                float p = open01(), a = alpha01(), s = scale01(), r = spinDeg(), o = originLerp();
                frame(false, t, false);
                assertEquals(p, open01());
                assertEquals(a, alpha01());
                assertEquals(s, scale01());
                assertEquals(r, spinDeg());
                assertEquals(o, originLerp());
                frame(false, t += 25_000_000L, false);
                float closing = open01();
                assertTrue(closing < p && closing > 0);
                frame(true, t, false);
                assertEquals(closing, open01());
                assertTrue(frame(true, t, true).changed());
                assertEquals(1f, alpha01());
                assertSame(frame(true, t + 1, true), frame(true, t + 2, true));
                frame(false, t + 3, true);
                assertTrue(hidden());
                frame(true, t + 30_000_000_000L, false);
                assertTrue(hidden(), "dormant time must not count as an opening frame");
            }
        } finally {
            resetScene();
        }
    }

    @Test
    void disabledRadiusControlAccountsForTheCurrentInnerShellWithoutMutatingIt() {
        float inner = param(P_FIELD_INNER), outer = param(P_FIELD_OUTER);
        try {
            setParam(P_FIELD_INNER, 3f);
            setParam(P_FIELD_OUTER, PARAM_MIN[P_FIELD_OUTER]);
            float before = param(P_FIELD_OUTER);
            assertTrue(before > PARAM_MIN[P_FIELD_OUTER]);
            assertFalse(canNudge(P_FIELD_OUTER, -1));
            assertTrue(canNudge(P_FIELD_OUTER, 1));
            assertEquals(before, param(P_FIELD_OUTER));
            assertEquals(before, nudge(P_FIELD_OUTER, -1));
        } finally {
            setParam(P_FIELD_INNER, inner);
            setParam(P_FIELD_OUTER, outer);
        }
    }
}
