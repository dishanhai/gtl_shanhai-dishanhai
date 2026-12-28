package com.dishanhai.gt_shanhai.common.machine.heliolift;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*;

class HelioliftUpgradesTest {
    @Test void everyProcessHasAReachableBranchAndCompletePrerequisites() {
        var ids = new HashSet<String>();
        int previous = 0;
        for (int milestone : MILESTONES) {
            assertEquals(milestone, next(previous));
            assertTrue(milestone <= HelioliftTariff.of(HelioliftLayout.Tier.O).nextLimit(previous));
            previous = milestone;
        }
        assertEquals(96, next(96));
        int done = 0, installed = 0;
        for (Node node : Node.values()) {
            assertFalse(node.available(node.slots() - 1, done));
            assertTrue(node.available(node.slots(), done));
            assertFalse(node.recipes().isEmpty());
            for (var recipe : node.recipes()) {
                assertSame(node, nodeOf(recipe));
                assertTrue(ids.add(recipe.id()));
                assertFalse(HelioliftProgram.groups(HelioliftLayout.Tier.O, node.slots(), recipe.beams()).isEmpty());
            }
            done |= node.bit();
            installed = Math.max(installed, node.slots());
            assertTrue(consistent(installed, done));
            for (Node parent : node.parents()) {
                assertTrue(parent.ordinal() < node.ordinal());
                assertTrue(parent.slots() <= node.slots());
                assertFalse(node.available(installed, done & ~parent.bit()));
            }
        }
        assertEquals(40, ids.stream().filter(HelioliftUpgrades::original).count());
        assertEquals(64, ids.size());
        assertEquals(7, MAINS.size());
        assertEquals(14, SPECIALTIES.size());
        assertEquals(2_097_151, done);
        assertFalse(consistent(96, done | 1 << 21));
        assertFalse(consistent(96, RING.bit()));
    }

    @Test void issuingAndEditingAPlanCannotUnlockItsSuccessors() {
        var s = new HelioliftIndustry(HelioliftTariff.of(HelioliftLayout.Tier.O));
        assertTrue(SEPARATION.available(6, 0));
        assertFalse(SMELTING.available(96, 0));
        s.totals.completed.put("refractory_metals", 1L);
        assertTrue(SMELTING.available(6, completed(s)));
        assertFalse(RECONSTRUCTION.available(6, completed(s)));
        assertTrue(RECONSTRUCTION.available(8, completed(s)));
        assertFalse(CONFINEMENT.available(96, completed(s)));
        s.totals.completed.put("armor", 1L);
        s.totals.completed.put("superheavy_alloys", 1L);
        assertFalse(CONFINEMENT.available(96, completed(s)));
        s.totals.completed.put("dwarf_matter", 1L);
        s.totals.completed.put("dense_matter", 1L);
        assertTrue(CONFINEMENT.available(48, completed(s)));
        assertFalse(RING.available(96, completed(s)));
        var order = new HelioliftProgram.Order("stellar_torrent", List.of(new HelioliftProgram.Group(1,255)),
                HelioliftProgram.Policy.BATCHES,0,1);
        var plan = new HelioliftProgram.Plan("Full", List.of(order));
        s.savePlan(0, plan);
        assertFalse(valid(96, s));
        s.totals.abandoned.put("chaos", 1L);
        assertFalse(valid(96, s));
        s.totals.completed.put("chaos", 1L);
        assertTrue(valid(96, s));
        assertFalse(valid(48, s));
        s.counts.get(0)[0] = 0;
        assertTrue(valid(96, s));
    }
}
