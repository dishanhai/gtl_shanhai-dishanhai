package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Reading;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.DURATION;
import static org.junit.jupiter.api.Assertions.*;

/** Exposes only validated projections to codec tests. The scheduler, account and probe stay package-private. */
public final class HelioliftIndustrialSamples {
    private HelioliftIndustrialSamples() {}

    public record Ring(View unobserved, View paid, View blocked, View stale, View budget, View partial, View empty) {}

    public record Resonance(View paid, View disconnected, View resumed) {}

    public static Resonance resonance() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        var obs = new HelioliftIndustrialObservation();
        assertTrue(f.ledger.linkHarvester(f.star, f.s.owner, GlobalPos.of(Level.NETHER, BlockPos.ZERO)));
        var order = new Order("foundry_metals", List.of(new Group(1, 1)), Policy.BATCHES, 0, 1);
        f.start(new Plan("resonance", List.of(order)));
        var source = new HelioliftWork.Linked(null, f.link, () -> f.s.harvester != null);
        int mask = f.s.site.all;
        obs.settle(1, f.s, mask, 0, List.of(), () -> f.s.industry.tick(f.s, mask, f.link, source));
        var paid = snapshot(f.star, 1, obs);
        assertTrue(f.ledger.linkHarvester(f.star, f.s.owner, null));
        obs.changed(f.s);
        f.link.refuseCompute = true;
        var disconnected = measure(f, obs, 2);
        f.link.refuseCompute = false;
        return new Resonance(paid, disconnected, measure(f, obs, 3));
    }

    public static Ring ring() {
        return ring(start(Tier.O, "cosmic_torrent", 0xff, 1), DURATION);
    }

    public static Ring unifiedRing() {
        return ring(startUnifiedRing(), Pace.BASE.ticksPerBatch());
    }

    static HelioliftIndustrialFixture startUnifiedRing() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        for (var node : HelioliftUpgrades.Node.MAINS) {
            if (node == HelioliftUpgrades.Node.RING) break;
            runCatalogueBatch(f, List.of(node.recipes().getFirst()));
        }
        f.start(new Plan("observe", List.of(new Order("cosmic_torrent", List.of(new Group(1, 255)), Policy.BATCHES, 0, 1))));
        return f;
    }

    private static Ring ring(HelioliftIndustrialFixture f, int duration) {
        var obs = new HelioliftIndustrialObservation();
        var unobserved = snapshot(f.star, 0, obs);
        var paid = measure(f, obs, 1);
        var beams = f.s.site.layout.beams();
        var faults = new HashMap<BlockPos, Reading>();
        faults.put(beams.getFirst().source(), Reading.BLOCKED);
        faults.put(beams.get(1).path().getFirst(), Reading.BLOCKED);
        for (int i = 2; i < beams.size(); i++) faults.put(beams.get(i).source(), Reading.UNKNOWN);
        var issues = new ArrayList<Issue>();
        var optics = f.s.site.observe((pos, lens) -> faults.getOrDefault(pos, Reading.CLEAR), issues::add);
        obs.settle(2, f.s, optics.open(), optics.unknown(), issues, () -> f.tick(optics.open()));
        var blocked = snapshot(f.star, 2, obs);
        var stale = snapshot(f.star, 4, obs);
        obs.idle(5, f.s, Condition.BUDGET);
        var budget = snapshot(f.star, 5, obs);
        for (int tick = 2; tick < duration; tick++) f.tick(f.s.site.all);
        f.link.insertLimit = 37;
        var partial = measure(f, obs, duration + 4);
        f.link.insertLimit = Long.MAX_VALUE;
        var empty = measure(f, obs, duration + 5);
        return new Ring(unobserved, paid, blocked, stale, budget, partial, empty);
    }

    public record Receipts(View held, View refunded, View retired) {}

    public static Receipts receipts() {
        var f = start(Tier.STANDARD, "armor", 1, 1);
        var obs = new HelioliftIndustrialObservation();
        f.link.extractLimit = 7;
        var held = measure(f, obs, 1);
        assertTrue(f.act(PAUSE, -1, null));
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.REFUND, 1));
        obs.changed(f.s);
        var refunded = measure(f, obs, 2);
        f.link.extractLimit = Long.MAX_VALUE;
        assertTrue(f.act(RUN, -1, null));
        measure(f, obs, 3);
        assertTrue(f.act(PAUSE, -1, null));
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.RETIRE, 0));
        obs.changed(f.s);
        return new Receipts(held, refunded, snapshot(f.star, 4, obs));
    }

    static void runCatalogueBatch(HelioliftIndustrialFixture f, List<HelioliftRecipe> recipes) {
        int unlocked = f.s.account.getUnlocked();
        var catalogue = new ArrayList<Order>();
        int[] used = new int[f.star.price.getRanks()];
        for (var recipe : recipes) {
            var group = groups(Tier.O, unlocked, recipe.beams()).stream()
                    .filter(g -> (used[g.layer() - 1] & g.mask()) == 0).findFirst().orElseThrow();
            used[group.layer() - 1] |= group.mask();
            catalogue.add(new Order(recipe.id(), List.of(group), Policy.BATCHES, 0, 1));
        }
        f.start(new Plan("Catalogue", catalogue));
        int duration = f.s.site.unified ? Pace.BASE.ticksPerBatch() : DURATION;
        for (int tick = 0; tick < duration; tick++) f.tick(f.s.site.all);
    }

    static void runUnifiedCatalogue(HelioliftIndustrialFixture f) {
        assertTrue(f.s.site.unified);
        assertEquals(64, HelioliftRecipe.all().size());
        int completed = 0;
        for (var node : HelioliftUpgrades.Node.values()) {
            assertTrue(node.available(f.s.account.getUnlocked(), completed), node.name());
            var recipes = node.recipes();
            assertFalse(recipes.isEmpty(), node.name());
            runCatalogueBatch(f, recipes);
            completed |= node.bit();
            assertEquals(completed, HelioliftUpgrades.completed(f.s.industry), node.name());
        }
        assertEquals(0x1f_ffff, completed);
        assertEquals(64, f.s.industry.totals.completed.size());
    }

    public static View largest() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        // The original 62 beams and 51 additional beams must run in separate waves on a 96-slot shell.
        var recipes = HelioliftRecipe.all();
        runCatalogueBatch(f, recipes.subList(0, 23));
        runCatalogueBatch(f, recipes.subList(23, 40));
        return fullBank(f, 2);
    }

    public static View largestUnified() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        runUnifiedCatalogue(f);
        return fullBank(f, HelioliftUpgrades.Node.values().length);
    }

    private static View fullBank(HelioliftIndustrialFixture f, int waves) {
        int unlocked = f.s.account.getUnlocked();
        var orders = groups(Tier.O, unlocked, 1).stream()
                .map(g -> new Order("superheavy_elements", List.of(g), Policy.PRIORITY, 0, Long.MAX_VALUE)).toList();
        for (int i = 0; i < 8; i++) assertTrue(f.act(SAVE, i, new Plan("编".repeat(24), orders)));
        assertTrue(f.act(SELECT, 7, null));
        assertTrue(f.act(RUN, -1, null));
        int duration = f.s.site.unified ? Pace.BASE.ticksPerBatch() : DURATION;
        for (int tick = 1; tick < duration - 1; tick++) f.tick(f.s.site.all);
        var result = measure(f, new HelioliftIndustrialObservation(), (waves + 1L) * duration - 1);
        assertEquals(HelioliftIndustry.MEDIA.keySet(), result.machine().industrial().stock().keySet());
        return result;
    }
}
