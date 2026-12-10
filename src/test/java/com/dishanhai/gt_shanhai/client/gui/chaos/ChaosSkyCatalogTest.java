package com.dishanhai.gt_shanhai.client.gui.chaos;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class ChaosSkyCatalogTest {
    private static byte[] resource() throws IOException {
        try (var stream = ChaosSkyCatalogTest.class.getResourceAsStream("/assets/gt_shanhai/star_catalog/chaos_hyg_v44.bin")) {
            assertNotNull(stream);
            return stream.readAllBytes();
        }
    }

    @Test
    void catalogKeepsMeasuredFluxOrderAndDirectionsAtBothQualityLevels() throws IOException {
        var catalog = ChaosSkyCatalog.read(new ByteArrayInputStream(resource()));
        assertEquals(8920, catalog.lowCount());
        assertEquals(20125 * ChaosSkyCatalog.STRIDE, catalog.vertices().length);
        var v = catalog.vertices();
        for (int i = 0; i < v.length; i += ChaosSkyCatalog.STRIDE) {
            assertEquals(1, Math.sqrt(v[i] * v[i] + v[i+1] * v[i+1] + v[i+2] * v[i+2]), 1e-7);
            if (i > 0) assertTrue(v[i+3] >= v[i-2]);
        }
        assertEquals(6.5, v[(catalog.lowCount()-1)*5+3], .000001);
        assertTrue(v[catalog.lowCount()*5+3] > 6.5);
        assertEquals(-1.44, v[3], .000001); // Sirius
        assertEquals(.009, v[4], .000001);
        assertEquals(7.25, v[v.length-2], .000001);
    }

    @Test
    void orionAnchorsRemainFixedAndEastIsLeft() throws IOException {
        byte[] data = resource();
        var catalog = ChaosSkyCatalog.read(new ByteArrayInputStream(data));
        var binary = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        // HYG IDs for the three independently verified Orion belt stars, west to east.
        int[] ids = {25865, 26246, 26662};
        double[] expectedRa = {83.001668, 84.053387, 85.189698};
        var camera = ChaosSkyCatalog.camera(0, true);
        double prev = Double.POSITIVE_INFINITY;
        for (int j = 0; j < ids.length; j++) {
            int i = 0;
            while (i < ChaosSkyCatalog.COUNT && binary.getInt(i * 24 + 20) != ids[j]) i++;
            assertTrue(i < ChaosSkyCatalog.COUNT, "Orion anchor " + ids[j]);
            float[] v = catalog.vertices();
            int at = i * 5;
            assertEquals(expectedRa[j], Math.toDegrees(Math.atan2(v[at+1], v[at])), .00001);
            double east = -v[at] * camera.sinRa() + v[at+1] * camera.cosRa();
            double z = (v[at] * camera.cosRa() + v[at+1] * camera.sinRa()) * camera.cosDec()
                        + v[at+2] * camera.sinDec();
            double ndcX = -east / (z * ChaosSkyCatalog.TAN_VERTICAL * 1.6);
            assertTrue(ndcX < prev && Math.abs(ndcX) < 1);
            prev = ndcX;
        }
    }

    @Test
    void motionIsClosedLoopAndReducedMotionStopsAtReferenceOrientation() {
        var initial = ChaosSkyCatalog.camera(0, false);
        assertEquals(initial, ChaosSkyCatalog.camera(240000, false));
        assertEquals(initial, ChaosSkyCatalog.camera(61433, true));
        var later = ChaosSkyCatalog.camera(32000, false);
        assertNotEquals(initial.phase(), later.phase());
        assertEquals(initial.cosRa(), later.cosRa());
        assertEquals(initial.sinRa(), later.sinRa());
        assertEquals(initial.cosDec(), later.cosDec());
        assertEquals(initial.sinDec(), later.sinDec());
    }

    @Test
    void rejectsTruncatedAndMalformedData() throws IOException {
        byte[] data = resource();
        assertThrows(IOException.class, () -> ChaosSkyCatalog.read(new ByteArrayInputStream(new byte[data.length - 1])));
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putFloat(0, Float.NaN);
        assertThrows(IOException.class, () -> ChaosSkyCatalog.read(new ByteArrayInputStream(data)));
    }
}
