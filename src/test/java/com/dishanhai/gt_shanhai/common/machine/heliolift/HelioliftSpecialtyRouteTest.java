package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercise every guide on one unified station. The external network supplies a finite stock of samples. */
class HelioliftSpecialtyRouteTest {
    private HelioliftLedger ledger = new HelioliftLedger(UUID.randomUUID());
    private HelioliftLedger.Star star = ledger.commission(new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER);
    private final FakeLink link = new FakeLink();

    @Test void allTwentyOneGuidesRunAtTheirFirstMilestoneAndSurviveReloadingBetweenExpansions() {
        assertNotNull(star);
        assertEquals(64, HelioliftRecipe.all().size());
        var supplies = new HashMap<>(Map.of(WATER, 6_750_208_000L, STABILIZER, 2L, MATRIX, 34L, COIL, 1L, SYNC, 1L));
        var outputs = new HashMap<String, Long>();
        // The first 23 processes predate the finite guides. Each of the remaining 41 must run once.
        for (var recipe : HelioliftRecipe.all().subList(23, 64)) {
            for (var product : recipe.outputs()) {
                if (recipe.family() != HelioliftRecipe.Family.SEPARATION)
                    supplies.merge(product.id(), product.fluid() ? 1000L : 64L, Math::addExact);
                outputs.merge(product.id(), product.amount(), Math::addExact);
            }
        }
        HelioliftIndustry.MEDIA.keySet().forEach(id -> link.inputs.put(id, 0L));
        link.inputs.putAll(supplies);
        link.balance = BigInteger.valueOf(12_441_983_385_600L);

        int done = 0;
        for (int slots : List.of(6, 8, 24, 48, 96)) {
            expand(slots);
            for (var node : Node.values()) {
                if (node.slots() != slots) continue;
                assertTrue(node.available(slots, done), node.name());
                var guide = presets(Tier.O, slots, done).stream()
                        .filter(p -> presetIndex(p.name()) == guideIndex(node)).findFirst().orElseThrow();
                runGuide(guide, node, done);
                done |= node.bit();
            }
            var snapshot = ledger.save();
            ledger = HelioliftLedger.load(snapshot);
            star = ledger.get(star.system);
            assertEquals(snapshot, ledger.save());
            assertEquals(done, HelioliftUpgrades.completed(star.station.industry));
        }
        var state = star.station.industry;
        assertEquals((1 << 21) - 1, done);
        assertEquals(41, state.totals.completed.size());
        assertEquals(34, state.calibrated().size());
        assertEquals(103, star.done());
        assertEquals(691_097, star.free());
        assertEquals(0, star.lost());
        assertEquals(17, state.credit());
        assertEquals(supplies, link.taken);
        assertTrue(link.inputs.values().stream().allMatch(count -> count == 0));
        assertEquals(outputs, link.sent);
        assertEquals(BigInteger.ZERO, link.balance);
        assertEquals(405_012_480L, link.computed);
    }

    private void act(Action action, int slot, Plan plan) {
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, action, slot, plan), action.name());
    }

    private void expand(int slots) {
        var station = star.station;
        if (station.industry.selected() >= 0) act(CLASSIC, -1, null);
        assertTrue(ledger.control(star, OWNER, star.revision, HelioliftLedger.Control.UPGRADE, slots));
        var account = station.account;
        while (account.getMode() == Mode.UPGRADE) {
            fund(account);
            for (int i = 0; i < 20 && account.getMode() == Mode.UPGRADE; i++)
                assertTrue(account.tick(account.getLastStep() + 1, station.site.all, 0, n -> false) > 0);
        }
        assertEquals(slots, account.getUnlocked());
    }

    private void runGuide(Plan guide, Node node, int before) {
        var station = star.station;
        var state = station.industry;
        var delivered = Map.copyOf(link.sent);
        act(SAVE, 0, guide);
        act(SELECT, 0, null);
        act(EXPORT_ON, -1, null);
        act(RUN, -1, null);
        for (int tick = 1; tick < 240; tick++) state.tick(station, station.site.all, link, link);
        assertEquals(before, HelioliftUpgrades.completed(state), node.name());
        assertEquals(delivered, link.sent, node.name());
        state.tick(station, station.site.all, link, link);
        assertEquals(Mode.PAUSED, station.mode(), node.name());
        assertTrue(state.empty(), node.name());
        assertEquals(before | node.bit(), HelioliftUpgrades.completed(state), node.name());
        for (var order : guide.orders()) assertEquals(1L, state.totals.completed.get(order.recipe()), order.recipe());
        state.check(station.account);
    }
}
