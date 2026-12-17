package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumPolesTest {
    @Test
    void terminalCabinDoesNotInheritTheSouthPoleTransform() {
        int[] vertices = {0};
        MillenniumFixtures.emitCabin((x, y, z, u, v, part, face, id, edge, color) -> {
            assertEquals(18, part);
            assertNotEquals(MillenniumPoles.LAYER, part);
            assertTrue(Math.abs(y) < 7 && Math.abs(z) < 7);
            vertices[0]++;
        });
        assertTrue(vertices[0] > 0);
    }

    @Test
    void trianglesKeepOneJointAndOneInstallationTime() {
        int[] count = new int[6], vertices = {0};
        int[] joint = {0};
        float[] order = {0};
        var a = new Vector3f();
        var b = new Vector3f();
        var c = new Vector3f();
        var coils = new HashSet<Float>();
        var cards = new HashSet<Float>();
        MillenniumPoles.emit((x, y, z, rank, station, part, face, id, edge, color) -> {
            assertEquals(17, part);
            assertTrue(rank >= 0 && rank <= 1 && station >= 0 && station <= 1);
            assertEquals((x + 60) / 120, station, 1e-6);
            count[id]++;
            if (id == 5) coils.add(rank);
            if (x < -25 && y > 5 && face == MillenniumFixtures.Paint.ICE.ordinal()) cards.add(rank);
            int corner = vertices[0]++ % 3;
            c.set((float) x, (float) y, (float) z);
            if (corner == 0) {
                joint[0] = id;
                order[0] = rank;
                a.set(c);
            } else {
                assertEquals(joint[0], id);
                assertEquals(order[0], rank);
                if (corner == 1) b.set(c);
                else assertTrue(b.sub(a).cross(c.sub(a)).lengthSquared() > 1e-10f);
            }
        });
        assertEquals(0, vertices[0] % 3);
        for (int n : count) assertTrue(n > 0);
        assertEquals(5, coils.size());
        assertEquals(10, cards.size());
    }

    @Test
    void sweptPlatformsClearTheOuterShellAndBothInclinedBelts() {
        double scale = MillenniumPoles.SCALE, height = MillenniumPoles.HEIGHT;
        double innerBelt = MillenniumOrbit.radius(0) - MillenniumOrbit.HALF_WIDTH;
        MillenniumPoles.emit((x, y, z, rank, station, part, face, id, edge, color) -> {
            // Mirroring around Z preserves the radius. Bound the entire spinning yoke, not just one pose.
            double high = y, reach = Math.abs(z);
            if (id == 5) {
                double sweep = Math.hypot(y - 6.4, z + 2);
                high = 6.4 + sweep;
                reach = 2 + sweep;
            }
            double lowY = height + scale * y;
            assertTrue(lowY > 121);
            double travel = rank < .68f ? 5.62 : 1.32;
            double highY = height + scale * (high + travel);
            assertTrue(Math.hypot(highY, scale * Math.hypot(x, reach + 7.16)) < innerBelt);
        });
    }

    @Test
    void timingWrapsContinuouslyAndReducedMotionLocksThePose() {
        assertEquals(0, MillenniumPoles.phase(3200, false, false));
        assertEquals(0, MillenniumPoles.phase(3200 / 1.46, true, false));
        assertEquals(1.46, MillenniumPoles.phase(1200, true, false) / MillenniumPoles.phase(1200, false, false), 1e-6);
        assertEquals(0, MillenniumPoles.phase(123456789, true, true));
        assertEquals(MillenniumPoles.phase(123, false, false), MillenniumPoles.phase(320000123, false, false));
    }
}
