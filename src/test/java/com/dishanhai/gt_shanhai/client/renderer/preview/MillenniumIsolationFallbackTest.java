package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumIsolationFallbackTest {
    @Test
    void missingShaderOldConstructionAndMissingIsolateCapabilityAreIndependent() {
        assertTrue(MillenniumRenderer.useSimpleModel(6, 1, false, false, false));
        assertTrue(MillenniumRenderer.useSimpleModel(3, 2, true, false, true));
        assertTrue(MillenniumRenderer.useSimpleModel(6, 6, true, true, false));
        assertFalse(MillenniumRenderer.useSimpleModel(6, 0, true, false, false));
        assertFalse(MillenniumRenderer.useSimpleModel(6, 6, true, true, true));
        assertFalse(MillenniumRenderer.useSimpleModel(3, 2, true, true, true));
    }

    @Test
    void exactFallbackMeshContainsTheChosenBuiltShellOrCoreButNeverTheCage() {
        int[] expected = {0, 1, 2, 4, 8};
        for (int grade = 1; grade <= 6; grade++) {
            int shells = Math.min(4, grade);
            assertEquals(((1 << shells) - 1) | 16, MillenniumRenderer.simpleLayerMask(grade, 0));
            for (int part = 1; part <= 4; part++) {
                int mask = MillenniumRenderer.simpleLayerMask(grade, part);
                assertEquals(part <= shells ? expected[part] : 0, mask);
                if (mask != 0) {
                    var layers = new HashSet<Integer>();
                    MillenniumRenderer.emitSimpleLayer((x,y,z,u,v,layer,material,seed,edge,fallback) ->
                            layers.add(layer), Integer.numberOfTrailingZeros(mask));
                    assertEquals(java.util.Set.of(part - 1), layers);
                }
            }
            assertEquals(32, MillenniumRenderer.simpleLayerMask(grade, 6));
        }
        var layers = new HashSet<Integer>();
        var materials = new HashSet<Integer>();
        MillenniumRenderer.emitSimpleLayer((x,y,z,u,v,layer,material,seed,edge,fallback) -> {
            layers.add(layer);
            materials.add(material);
        }, 5);
        assertEquals(java.util.Set.of(5), layers);
        assertEquals(java.util.Set.of(5), materials);
    }
}
