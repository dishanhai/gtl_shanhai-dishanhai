package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.client.renderer.DeckContacts;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsteriaDeckTest {
    private final DeckContacts contacts = new DeckContacts();

    @Test
    void onlyTheOutboardEdgeNeedsAProjectedSkirt() throws IOException {
        // ASR1 face indices follow the normal table in asteria.vsh (+Z, +X, -Z, -X).
        record Face(int x, int z, int normal) {}
        var walls = new HashSet<Face>();
        var bridge = getClass().getResourceAsStream("/assets/gt_shanhai/asteria/bridge.bin.gz");
        assertNotNull(bridge);
        try (var input = AsteriaTable.original(bridge)) {
            int[] data = AsteriaAssets.readFaces(input);
            for (int i = 0; i < data.length; i += 4) {
                if ((short) data[i] == -14)
                    walls.add(new Face(data[i] >> 16, data[i + 1] >> 16, data[i + 1] >> 8 & 255));
            }
        }
        for (int x = -4; x <= 4; x++) {
            assertTrue(walls.contains(new Face(x, 142, 0)));
            assertFalse(walls.contains(new Face(x, 151, 2)));
        }
        for (int z = 143; z <= 150; z++) {
            assertTrue(walls.contains(new Face(-5, z, 1)));
            assertTrue(walls.contains(new Face(5, z, 3)));
        }
    }

    private void sample(double now, float x, int feet, int waves) {
        contacts.begin(now, false);
        if (feet != 0) contacts.touch(51, x, 1);
        contacts.finish(feet == 0 ? Set.of() : Set.of(51));
        assertEquals(feet, contacts.footCount());
        assertEquals(waves, contacts.waveCount());
    }

    @Test
    void stationaryContactDoesNotContinuouslyEmitWaves() {
        sample(10, 0, 0, 0);
        sample(11, 0, 1, 1);
        sample(11.5, .02f, 1, 1);
        sample(22, .03f, 1, 1);
        sample(43, .03f, 1, 0);
        sample(44, .8f, 1, 1);
        sample(46, 0, 0, 2);
        sample(68, 0, 0, 2);
        sample(79, 0, 0, 0);
    }

    @Test
    void rewindAndReducedMotionClearTransientRipples() {
        sample(10, 0, 1, 1);
        sample(2, 0, 0, 0);
        sample(3, 0, 1, 1);
        contacts.begin(4, true);
        contacts.touch(51, 0, 0);
        contacts.finish(Set.of(51));
        assertEquals(1, contacts.footCount());
        assertEquals(0, contacts.waveCount());
    }

    @Test
    void simultaneousLandingsStayInsideUniformBudget() {
        contacts.begin(80, false);
        for (int i = 1; i <= 12; i++) contacts.touch(i, i/4f, 0);
        contacts.finish(Set.of(1,2,3,4));
        assertEquals(4, contacts.footCount());
        assertEquals(4, contacts.waveCount());
        sample(82, 0, 0, 4);
    }
}
