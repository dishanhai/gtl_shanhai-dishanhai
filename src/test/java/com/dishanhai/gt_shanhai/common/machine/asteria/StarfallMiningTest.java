package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarfallMiningTest {
    @Test
    void debrisRequiresAnExplicitMiningOrderEvenAfterReload() {
        var id = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "asteria_mining/focused_starfall_debris");
        assertTrue(AsteriaPlan.explicit(id));
        assertFalse(AsteriaPlan.AUTO.allows(id));
        var selected = AsteriaPlan.AUTO.write();
        selected.putString("Recipe", id.toString());
        var plan = AsteriaPlan.read(selected);
        assertNotNull(plan);
        assertTrue(plan.allows(id));
        assertFalse(plan.allows(AsteriaPlan.ORDINARY_DRILLS.get(0)));
        assertEquals(plan, AsteriaPlan.read(plan.write()));
    }
}
