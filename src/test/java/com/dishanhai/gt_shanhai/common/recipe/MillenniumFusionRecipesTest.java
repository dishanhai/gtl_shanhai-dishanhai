package com.dishanhai.gt_shanhai.common.recipe;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumFusionRecipesTest {
    @Test
    void wholeMeuBoundariesSetFuelAndGuaranteedRawPlasmaPerBatch() {
        long[] first = {0, 161_000_000L, 321_000_000L, 641_000_000L, 1281_000_000L};
        for (int tier = 0; tier < first.length; tier++) {
            long last = tier == 4 ? Long.MAX_VALUE : first[tier + 1] - 1;
            for (long startup : new long[]{first[tier], last}) {
                assertEquals(4096L << tier, plasma(startup));
                assertEquals(16L << tier, byproduct(startup));
            }
        }
        assertEquals("gtceu:raw_star_matter_plasma", BYPRODUCT.toString());
    }

    @Test
    void copiesKeepSourceNamespaceAndFullPath() {
        var source = new ResourceLocation("gtceu:fusion_reactor/europium");
        var copy = id(source);
        assertEquals("gt_shanhai:millennium_synthesis/fusion/gtceu/fusion_reactor/europium", copy.toString());
        assertTrue(isFusion(copy));
        assertFalse(isFusion(source));
        assertFalse(isFusion(new ResourceLocation("other", copy.getPath())));
        assertNotEquals(copy, id(new ResourceLocation("other", source.getPath())));
    }
}
