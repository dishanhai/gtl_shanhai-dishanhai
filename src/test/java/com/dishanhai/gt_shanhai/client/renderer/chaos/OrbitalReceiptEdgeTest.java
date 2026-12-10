package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalReceiptEdgeTest {
    @Test void onlyOneImmediateReceiptCreatesASound() {
        assertTrue(OrbitalReceiptEdge.isSingleStep(0,1,5));
        assertTrue(OrbitalReceiptEdge.isSingleStep(17,18,10));
        assertFalse(OrbitalReceiptEdge.isSingleStep(17,19,5));
        assertFalse(OrbitalReceiptEdge.isSingleStep(-1,0,5));
        assertFalse(OrbitalReceiptEdge.isSingleStep(18,18,5));
        assertFalse(OrbitalReceiptEdge.isSingleStep(18,17,5));
        assertFalse(OrbitalReceiptEdge.isSingleStep(17,18,11));
        assertFalse(OrbitalReceiptEdge.isSingleStep(0,1,0));
        assertTrue(OrbitalReceiptEdge.isSingleStep(Long.MAX_VALUE-1,Long.MAX_VALUE,5));
    }
}
