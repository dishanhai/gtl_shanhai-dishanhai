package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise the production scheduler through the same plan operations used by the terminal. */
class HelioliftThroughputTest {
    private static final String WATER = "gtceu:grade_16_purified_water";
    private static final String STABILIZER = "gt_shanhai:heliolift_stabilizer";
    private static final String COIL = "gt_shanhai:heliolift_coil";
    private static final String MATRIX = "gt_shanhai:heliolift_matrix";
    private static final String SYNC = "gt_shanhai:heliolift_sync_core";

    static Stream<String> recipes() {
        return HelioliftRecipe.all().subList(0, 40).stream().map(HelioliftRecipe::id);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("recipes")
    void singleBatchAtMinimumTierUsesExactlyOneOpticalGroup(String id) {
        var recipe = HelioliftRecipe.find(id);
        assertNotNull(recipe);
        var tier = recipe.minimum();
        var fixture = new HelioliftIndustrialFixture(tier);
        var group = HelioliftProgram.groups(tier, fixture.s.account.getUnlocked(), recipe.beams()).getFirst();
        fixture.start(new Plan("P", List.of(batch(id, group))));
        int slots = recipe.beams();
        long water = switch (tier) {
            case STANDARD -> 4_096_000L;
            case AB -> 16_384_000L;
            case O -> 65_536_000L;
        };
        fixture.tick(group.mask());
        assertRunning(fixture, slots, slots, slots);
        assertSingleGroup(fixture, group, 1);
        for (int tick = 2; tick < 240; tick++) fixture.tick(group.mask());
        assertRunning(fixture, slots, slots, slots * 239L);
        assertSingleGroup(fixture, group, 239);
        assertTrue(fixture.link.sent.isEmpty(), id);
        fixture.tick(group.mask());
        assertFinished(fixture, Map.of(id, 1), slots, slots * water, slots * 3_932_160L);
    }

    static Stream<Arguments> fullLoads() {
        return Stream.of(Tier.values()).flatMap(tier -> HelioliftRecipe.all().subList(0, 40).stream()
                .filter(recipe -> recipe.minimum().ordinal() <= tier.ordinal())
                .map(recipe -> Arguments.of(tier, recipe.id())));
    }

    @ParameterizedTest(name = "{0} / {1}")
    @MethodSource("fullLoads")
    void everyEligibleRecipeCanFillTheShellAndDeliverItsEntireOutputOnTick240(Tier tier, String id) {
        var recipe = HelioliftRecipe.find(id);
        assertNotNull(recipe);
        var fixture = new HelioliftIndustrialFixture(tier);
        int slots = switch (tier) {
            case STANDARD -> 6;
            case AB -> 24;
            case O -> 96;
        };
        var groups = HelioliftProgram.groups(tier, slots, recipe.beams()).stream()
                // The four other legal quartet masks are alternatives on the same layer.
                .filter(g -> recipe.beams() != 4 || g.mask() == 0x1b || g.mask() == 0xe4).toList();
        int batches = slots / recipe.beams();
        assertEquals(batches, groups.size());
        fixture.start(new Plan("Full", List.of(new Order(id, groups, Policy.BATCHES, 0, batches))));
        for (int tick = 1; tick < 240; tick++) fixture.tick(fixture.s.site.all);
        assertRunning(fixture, slots, slots, 239L * slots);
        assertTrue(fixture.link.sent.isEmpty());
        fixture.tick(fixture.s.site.all);
        long water = switch (tier) {
            case STANDARD -> 24_576_000L;
            case AB -> 393_216_000L;
            case O -> 6_291_456_000L;
        };
        assertFinished(fixture, Map.of(id, batches), slots, water, slots * 3_932_160L);
        assertEquals(fixture.ledger.save(), HelioliftLedger.load(fixture.ledger.save()).save());
    }

    static Stream<Arguments> equipment() {
        return Stream.of(
                Arguments.of(Tier.STANDARD, "超并行仓", Map.of("dwarf_matter", 3), 6, 24_576_000L, 23_592_960L),
                Arguments.of(Tier.AB, "递归逆转", Map.of("cosmic_matter", 10, "dense_matter", 2),
                        24, 393_216_000L, 94_371_840L),
                Arguments.of(Tier.O, "日相地脉", Map.of("stellar_confinement", 8, "chaos", 16),
                        96, 6_291_456_000L, 377_487_360L));
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("equipment")
    void fullyLoadedEquipmentPlansFinishTogetherOnTick240(Tier tier, String name, Map<String, Integer> batches,
                                                          int slots, long water, long cwu) {
        var fixture = new HelioliftIndustrialFixture(tier);
        fixture.start(preset(fixture, name));
        for (int tick = 1; tick < 240; tick++) fixture.tick(fixture.s.site.all);
        assertRunning(fixture, slots, slots, slots * 239L);
        assertTrue(fixture.link.sent.isEmpty());
        fixture.tick(fixture.s.site.all);
        assertFinished(fixture, batches, slots, water, cwu);
    }

    @Test
    void stargateBaseUsesOnlyOneRingDuringTheLastOfFiftyThreeWaves() {
        var fixture = new HelioliftIndustrialFixture(Tier.O);
        fixture.start(preset(fixture, "星门基座"));
        int mask = fixture.s.site.all;
        for (int tick = 1; tick <= 12_480; tick++) fixture.tick(mask);
        assertEquals(4_992, fixture.star.done());
        assertEquals(19_629_342_720L, fixture.link.computed);
        fixture.tick(mask);
        assertRunning(fixture, 5_000, 8, 4_992L * 240 + 8);
        assertEquals(Map.of("gtceu:transcendentmetal", 9_984_000_000_000L,
                "gtceu:cosmic_superconductor", 5_750_784_000_000L), fixture.link.sent);
        for (int tick = 12_482; tick < 12_720; tick++) fixture.tick(mask);
        assertRunning(fixture, 5_000, 8, 1_199_992L);
        fixture.tick(mask);
        assertFinished(fixture, Map.of("spacetime_torrent", 625), 5_000, 327_680_000_000L, 19_660_800_000L);
        assertEquals(Map.of("gtceu:transcendentmetal", 10_000_000_000_000L,
                "gtceu:cosmic_superconductor", 5_760_000_000_000L), fixture.link.sent);
        assertEquals(84L, fixture.link.taken.get(STABILIZER));
        assertEquals(40, fixture.s.industry.credit());
        assertEquals(BigInteger.valueOf(12).multiply(BigInteger.TEN.pow(37)), fixture.link.spent);
    }

    @Test
    void repeatedRecipeUsesOneCalibrationButKeepsEachOrderTargetIndependent() {
        var fixture = new HelioliftIndustrialFixture(Tier.STANDARD);
        var once = batch("armor", new Group(1, 1));
        var twice = new Order("armor", List.of(new Group(1, 2)), Policy.BATCHES, 0, 2);
        fixture.start(new Plan("Armor", List.of(once, twice)));
        fixture.tick(3);
        assertRunning(fixture, 2, 2, 2);
        for (int tick = 2; tick <= 240; tick++) fixture.tick(3);
        assertEquals(2, fixture.star.done());
        fixture.tick(3);
        assertRunning(fixture, 3, 1, 481);
        for (int tick = 242; tick <= 480; tick++) fixture.tick(2);
        assertFinished(fixture, Map.of("armor", 3), 3, 12_288_000L, 11_796_480L);
    }

    @Test
    void mixedCatalogueSharesHardwareAndCombinesRepeatedFluidKeys() {
        var fixture = new HelioliftIndustrialFixture(Tier.O);
        var orders = new ArrayList<Order>();
        var batches = new HashMap<String, Integer>();
        // Single beams on layers 1–2, pairs on 3–4, quartets on 5–6 and full rings on 7–9.
        int[] pairs = {0x09, 0x12, 0x24, 0xC0};
        var processes = HelioliftRecipe.all().subList(0, 23);
        for (int i = 0; i < processes.size(); i++) {
            var process = processes.get(i);
            Group group;
            if (i < 10) group = new Group(1 + i / 8, 1 << (i % 8));
            else if (i < 16) group = new Group(3 + (i - 10) / 4, pairs[(i - 10) % 4]);
            else if (i < 20) group = new Group(5 + (i - 16) / 2, i % 2 == 0 ? 0x1B : 0xE4);
            else group = new Group(7 + (i - 20), 0xFF);
            orders.add(batch(process.id(), group));
            batches.put(process.id(), 1);
        }
        fixture.start(new Plan("Mixed", orders));
        for (int tick = 0; tick < 240; tick++) fixture.tick(fixture.s.site.all);
        assertFinished(fixture, batches, 62, 4_063_232_000L, 243_793_920L);
        assertEquals(89, fixture.link.sent.size());
        assertEquals(17L, fixture.link.taken.get(MATRIX));
        assertEquals(1L, fixture.link.taken.get(COIL));
        assertEquals(1L, fixture.link.taken.get(SYNC));
        assertEquals(3_000L, fixture.link.taken.get("gtceu:raw_star_matter_plasma"));
        assertEquals(32_432_275_456L, fixture.link.sent.get("gtceu:raw_star_matter_plasma"));

        var additions = HelioliftRecipe.all().subList(23, 40);
        HelioliftIndustrialSamples.runCatalogueBatch(fixture, additions);
        additions.forEach(recipe -> batches.put(recipe.id(), 1));
        assertFinished(fixture, batches, 113, 113 * 65_536_000L, 113 * 3_932_160L);
        assertEquals(122, fixture.link.sent.size());
        assertEquals(31L, fixture.link.taken.get(MATRIX));
        assertEquals(1L, fixture.link.taken.get(COIL));
        assertEquals(1L, fixture.link.taken.get(SYNC));
        assertEquals(6_000L, fixture.link.taken.get("gtceu:raw_star_matter_plasma"));
        assertEquals(45_433_268_736L, fixture.link.sent.get("gtceu:raw_star_matter_plasma"));
        assertEquals(fixture.ledger.save(), HelioliftLedger.load(fixture.ledger.save()).save());
    }

    @Test
    void legacyOShellRejectsEverySpecialtyBeforeSelectionOrPayment() {
        var fixture = new HelioliftIndustrialFixture(Tier.O);
        var saved = fixture.ledger.save();
        for (var recipe : HelioliftRecipe.all().subList(40, 64)) {
            var group = HelioliftProgram.groups(Tier.O, 96, recipe.beams()).getFirst();
            var plan = new Plan("Specialty", List.of(batch(recipe.id(), group)));
            assertTrue(HelioliftProgram.valid(plan, Tier.O, 96));
            assertFalse(fixture.act(Action.SAVE, 0, plan), recipe.id());
        }
        assertEquals(saved, fixture.ledger.save());
        assertTrue(fixture.link.taken.isEmpty());
        assertEquals(0, fixture.link.debits);
    }

    @Test
    void unifiedCataloguePaysOnceForEveryRecipeInDependencyOrder() {
        var fixture = new HelioliftIndustrialFixture(Tier.O, true);
        HelioliftIndustrialSamples.runUnifiedCatalogue(fixture);
        var batches = new HashMap<String, Integer>();
        HelioliftRecipe.all().forEach(recipe -> batches.put(recipe.id(), 1));
        assertFinished(fixture, batches, 165, 165 * 65_536_000L, 165 * 1_966_080L);
        assertEquals(122, fixture.link.sent.size());
        assertEquals(51L, fixture.link.taken.get(MATRIX));
        assertEquals(1L, fixture.link.taken.get(COIL));
        assertEquals(1L, fixture.link.taken.get(SYNC));
        assertEquals(7_000L, fixture.link.taken.get("gtceu:raw_star_matter_plasma"));
        assertEquals(46_037_248_512L, fixture.link.sent.get("gtceu:raw_star_matter_plasma"));
        var saved = fixture.ledger.save();
        assertEquals(saved, HelioliftLedger.load(saved.copy()).save());
    }

    private static Order batch(String id, Group group) {
        return new Order(id, List.of(group), Policy.BATCHES, 0, 1);
    }

    private static Plan preset(HelioliftIndustrialFixture fixture, String name) {
        return HelioliftProgram.presets(fixture.star.price.getTier(), fixture.s.account.getUnlocked()).stream()
                .filter(plan -> name.equals(plan.name())).findFirst().orElseThrow();
    }

    private static BigInteger power(HelioliftIndustrialFixture fixture, long slotTicks) {
        if (fixture.s.site.unified) return BigInteger.valueOf(503_316_480L).multiply(BigInteger.valueOf(slotTicks));
        int exponent = switch (fixture.star.price.getTier()) {
            case STANDARD -> 12;
            case AB -> 20;
            case O -> 32;
        };
        return BigInteger.TEN.pow(exponent).multiply(BigInteger.valueOf(slotTicks));
    }

    private static void assertSingleGroup(HelioliftIndustrialFixture fixture, Group group, int progress) {
        var price = fixture.star.price;
        for (int i = 0; i < price.getSlots(); i++) {
            int layer = i / price.getBeams() + 1;
            int ray = 1 << (i % price.getBeams());
            boolean occupied = layer == group.layer() && (ray & group.mask()) != 0;
            assertEquals(occupied ? progress : 0, fixture.s.industry.progress(i), "slot " + i);
        }
    }

    private static void assertRunning(HelioliftIndustrialFixture fixture, int started, int active, long slotTicks) {
        fixture.s.industry.check(fixture.s.account);
        assertEquals(Mode.RUN, fixture.s.mode());
        assertEquals(started, fixture.s.industry.started());
        assertEquals(active, fixture.s.industry.active());
        assertEquals(started - active, fixture.star.done());
        assertEquals(fixture.star.price.getQuota() - started, fixture.star.free());
        assertEquals(power(fixture, slotTicks), fixture.link.spent);
        assertEquals(slotTicks * 16_384L, fixture.link.computed);
        var totals = fixture.s.industry.totals;
        assertEquals(slotTicks, totals.ticks);
        assertEquals(fixture.link.spent, totals.energy(fixture.star.price));
        assertEquals(fixture.link.computed, totals.computation());
        assertEquals(fixture.link.taken, totals.supplies(fixture.star.price, active));
    }

    private static void assertFinished(HelioliftIndustrialFixture fixture, Map<String, Integer> batches,
                                       int slots, long water, long cwu) {
        fixture.s.industry.check(fixture.s.account);
        assertEquals(Mode.PAUSED, fixture.s.mode());
        assertEquals(slots, fixture.star.done());
        assertEquals(0, fixture.star.lost());
        assertEquals(0, fixture.s.industry.active());
        assertEquals(fixture.star.price.getQuota() - slots, fixture.star.free());
        var sent = new HashMap<String, Long>();
        var taken = new HashMap<String, Long>();
        var media = new HashMap<String, Boolean>();
        var calibrated = new HashSet<String>();
        taken.put(WATER, water);
        taken.put(STABILIZER, Math.ceilDiv((long) slots, 60L));
        batches.forEach((id, count) -> {
            var recipe = HelioliftRecipe.find(id);
            assertNotNull(recipe);
            boolean calibrate = recipe.family() != Family.SEPARATION;
            if (calibrate) {
                calibrated.add(id);
                taken.put(COIL, 1L);
                taken.merge(MATRIX, 1L, Math::addExact);
            }
            if (recipe.family() == Family.RING) taken.put(SYNC, 1L);
            for (var output : recipe.outputs()) {
                sent.merge(output.id(), Math.multiplyExact(output.amount(), count), Math::addExact);
                if (calibrate) taken.merge(output.id(), output.fluid() ? 1_000L : 64L, Math::addExact);
                media.put(output.id(), output.fluid());
            }
        });
        assertEquals(calibrated, Set.copyOf(fixture.s.industry.calibrated()));
        assertEquals(taken, fixture.link.taken);
        assertEquals((60 - slots % 60) % 60, fixture.s.industry.credit());
        int debits = fixture.link.debits;
        assertFalse(fixture.act(Action.RUN, -1, null), "Completed targets cannot be charged again");
        // An idle update may forward pending receipts. It cannot buy any further work.
        for (int i = 0; i < 20; i++) fixture.tick(fixture.s.site.all);
        fixture.s.industry.check(fixture.s.account);
        assertEquals(Mode.PAUSED, fixture.s.mode());
        assertEquals(debits, fixture.link.debits);
        assertEquals(0, fixture.link.refunds);
        assertEquals(power(fixture, slots * (fixture.s.site.unified ? 120L : 240L)), fixture.link.spent);
        assertEquals(cwu, fixture.link.computed);
        assertEquals(slots, fixture.s.industry.started());
        assertEquals(0, fixture.s.industry.pending());
        assertEquals(0, fixture.s.industry.held());
        assertEquals(sent, fixture.link.sent);
        assertEquals(taken, fixture.link.taken);
        for (var id : taken.keySet()) media.putIfAbsent(id, id.equals(WATER));
        assertEquals(media, fixture.link.media);
        var totals = fixture.s.industry.totals;
        assertEquals(batches.keySet(), totals.completed.keySet());
        batches.forEach((id, count) -> assertEquals(count.longValue(), totals.completed.get(id), id));
        assertTrue(totals.abandoned.isEmpty());
        assertEquals(calibrated, totals.calibrations.keySet());
        totals.calibrations.forEach((id, count) -> assertEquals(1L, count, id));
        assertEquals(sent, totals.produced());
        assertEquals(taken, totals.supplies(fixture.star.price, 0));
        assertEquals(fixture.link.spent, totals.energy(fixture.star.price));
        assertEquals(cwu, totals.computation());
    }
}
