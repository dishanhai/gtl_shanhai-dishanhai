package com.dishanhai.gt_shanhai.network;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.network.SelectableRecipeTypeSetPacket.canSelectModule;
import static org.junit.jupiter.api.Assertions.*;

class GuixuControlAccessTest {
    private record Module(int position) {}

    @Test
    void aHostMenuCannotEditItsModulesOrAnEqualReplacement() {
        Module module = new Module(14);
        assertTrue(canSelectModule(module, module, true, () -> true));
        assertFalse(canSelectModule(module, new Object(), true, () -> fail("host menu")));
        assertFalse(canSelectModule(new Module(14), module, true, () -> fail("replaced module")));
        assertFalse(canSelectModule(module, null, true, () -> fail("closed menu")));
    }

    @Test
    void invalidSessionOrRevokedClaimPreventsTheNextEdit() {
        Module module = new Module(14);
        assertFalse(canSelectModule(module, module, false, () -> fail("invalid session")));
        assertTrue(canSelectModule(module, module, true, () -> true));
        assertFalse(canSelectModule(module, module, true, () -> false));
    }
}
