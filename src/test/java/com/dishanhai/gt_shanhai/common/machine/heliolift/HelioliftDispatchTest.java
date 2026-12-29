package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.CWU;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.WATER;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.power;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy.*;
import static org.junit.jupiter.api.Assertions.*;

/** Advance the real scheduler one tick at a time, including stalls and recovery. */
class HelioliftDispatchTest {
    private static final int DURATION = 240;
    private static final String ARMOR = "armor";
    private static final String METALS = "refractory_metals";

    private static Order order(String id, Policy policy, int product, long target, int... masks) {
        return new Order(id, Arrays.stream(masks).mapToObj(mask -> new Group(1, mask)).toList(),
                policy, product, target);
    }

    private static HelioliftIndustrialFixture start(Order... orders) {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        f.start(new Plan("dispatch", List.of(orders)));
        return f;
    }

    private static HelioliftIndustrialFixture single() {
        return start(order(ARMOR, BATCHES, 0, 1, 1));
    }

    private static void run(HelioliftIndustrialFixture f, int ticks) {
        for (int t = 0; t < ticks; t++) f.tick(f.s.site.all);
    }

    private static long total(Map<String, Long> amounts) {
        return amounts.values().stream().mapToLong(Long::longValue).sum();
    }

    private static long units(String recipe) {
        return HelioliftRecipe.find(recipe).outputs().stream().mapToLong(Product::amount).sum();
    }

    private static void assertExported(HelioliftIndustrialFixture f, String recipe, int batches) {
        for (var product : HelioliftRecipe.find(recipe).outputs()) {
            assertEquals(product.amount() * batches, f.link.sent.getOrDefault(product.id(), 0L), product.id());
        }
    }

    private static void assertPaid(HelioliftIndustrialFixture f, long slotTicks) {
        assertEquals(power(Tier.STANDARD).multiply(BigInteger.valueOf(slotTicks)), f.link.spent);
        assertEquals(CWU * slotTicks, f.link.computed);
    }

    private static void assertNoStart(HelioliftIndustrialFixture f) {
        var account = f.s.industry;
        assertEquals(0, account.started());
        assertEquals(0, account.active());
        assertEquals(0, account.atRisk());
        assertEquals(0, account.credit());
        assertEquals(0, account.pending());
        assertTrue(account.calibrated().isEmpty());
        assertEquals(total(f.link.taken), account.held());
        assertPaid(f, 0);
    }

    @Test
    void absentWaterCannotSpendACreditOrStartTheCalibration() {
        var f = single();
        f.link.inputs.put(WATER, 0L);
        run(f, 3);
        assertNoStart(f);
        assertEquals(0, f.link.debits);
        assertEquals(0L, f.link.taken.getOrDefault(WATER, 0L));
        f.link.inputs.remove(WATER);
        run(f, 1);
        assertEquals(1, f.s.industry.started());
        assertEquals(1, f.s.industry.progress(0));
        assertPaid(f, 1);
    }

    @Test
    void missingCalibrationDoesNotBlockOtherRecipesOrOutliveTheCurrentQuote() {
        var f = start(order(ARMOR, PRIORITY, 0, Long.MAX_VALUE, 1, 2),
                order(ARMOR, LOOP, 0, 0, 4), order(METALS, PRIORITY, 0, 1, 8));
        f.link.inputs.put(HelioliftProgram.MATRIX, 0L);
        run(f, 1);
        assertEquals(1, f.s.industry.started());
        assertEquals(1, f.s.industry.progress(3));
        assertEquals("gt_shanhai.heliolift.limit.matrix", f.s.industry.limit());
        f.link.inputs.put(HelioliftProgram.MATRIX, 1L);
        f.tick(f.s.site.all & ~1);
        assertEquals(0, f.s.industry.progress(0));
        assertEquals(1, f.s.industry.progress(1));
        assertEquals(1, f.s.industry.progress(2));
        assertEquals(2, f.s.industry.progress(3));
        run(f, 1);
        assertEquals(4, f.s.industry.started());
        assertEquals(1L, f.link.taken.get(HelioliftProgram.MATRIX));
        assertPaid(f, 8);
    }

    @Test
    void aBlockedGroupStillCoversItsInventoryTargetWhileAnotherOrderStarts() {
        var f = start(order(ARMOR, PRIORITY, 0, 1, 1, 2), order(METALS, STOCK, 0, 1, 4));
        f.link.cwu = CWU;
        run(f, 1);
        f.tick(f.s.site.all & ~1);
        assertEquals(1, f.s.industry.progress(0));
        assertEquals(0, f.s.industry.progress(1));
        assertEquals(1, f.s.industry.progress(2));
        assertPaid(f, 2);
    }

    @Test
    void returningPartialReceiptsWaitsForTheOutputGridAndCannotPayTwice() {
        var f = single();
        f.link.extractLimit = 1;
        run(f, 1);
        assertNoStart(f);
        long held = f.s.industry.held();
        assertTrue(held > 0);
        assertTrue(f.act(Action.PAUSE, -1, null));
        f.link.insertLimit = 0;
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, HelioliftLedger.Control.REFUND, 1));
        run(f, 2);
        assertTrue(f.link.sent.isEmpty());
        assertEquals(held, f.s.industry.held());
        f.link.insertLimit = Long.MAX_VALUE;
        run(f, 4);
        assertEquals(f.link.taken, f.link.sent);
        assertEquals(0, f.s.industry.held());
        assertEquals(0, f.s.industry.started());
        assertPaid(f, 0);
    }

    @Test
    void aPartialImportIsAppliedToTheRetryWithoutChargingForASecondSample() {
        var normal = single();
        run(normal, 1);
        var f = single();
        f.link.extractLimit = 1;
        run(f, 1);
        assertNoStart(f);
        assertTrue(f.s.industry.held() > 0);
        f.link.extractLimit = Long.MAX_VALUE;
        run(f, 1);
        assertEquals(normal.link.taken, f.link.taken);
        assertEquals(normal.s.industry.calibrated(), f.s.industry.calibrated());
        assertEquals(0, f.s.industry.held());
        assertEquals(1, f.s.industry.progress(0));
        assertPaid(f, 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedPaymentLeavesInputsHeldAndOnlyARejectedComputeCommitReversesEu(boolean refuseCompute) {
        var f = single();
        var balance = f.link.balance;
        f.link.refuseCompute = refuseCompute;
        f.link.refuseDebit = !refuseCompute;
        run(f, 1);
        assertNoStart(f);
        assertEquals(balance, f.link.balance);
        assertEquals(refuseCompute ? 1 : 0, f.link.debits);
        assertEquals(refuseCompute ? 1 : 0, f.link.refunds);
        assertTrue(f.s.industry.held() > 0);
        var receipt = Map.copyOf(f.link.taken);
        f.link.refuseCompute = f.link.refuseDebit = false;
        f.link.extractLimit = 0;
        run(f, 1);
        assertPaid(f, 1);
        assertEquals(receipt, f.link.taken);
        assertEquals(0, f.s.industry.held());
        assertEquals(1, f.s.industry.started());
        assertEquals(1, f.s.industry.progress(0));
    }

    @Test
    void anOccludedRayFreezesOnlyItsEntirePairAndPreservesBothSlots() {
        var f = start(order("dwarf_matter", BATCHES, 0, 1, 0x05),
                order(ARMOR, BATCHES, 0, 1, 0x02));
        run(f, 1);
        var account = f.s.industry;
        assertEquals(3, account.active());
        assertEquals(3, account.started());
        for (int i = 0; i < 3; i++) f.tick(f.s.site.all & ~0x04);
        assertEquals(1, account.progress(0));
        assertEquals(1, account.progress(2));
        assertEquals(4, account.progress(1));
        assertEquals(6, account.atRisk());
        assertPaid(f, 6);
        run(f, DURATION - 4);
        assertEquals(2, account.active());
        assertEquals(DURATION - 3, account.progress(0));
        assertEquals(account.progress(0), account.progress(2));
        run(f, 5);
        assertEquals(0, account.active());
        assertEquals(3, account.started());
        assertPaid(f, 3L * DURATION);
        assertExported(f, ARMOR, 1);
        assertExported(f, "dwarf_matter", 1);
    }

    @Test
    void twoFullWavesApplyBackpressureAndPartialExportsConserveEveryProduct() {
        var f = start(order(ARMOR, LOOP, 0, 0, 1, 2, 4, 8, 16, 32));
        f.link.insertLimit = 0;
        run(f, 2 * DURATION + 4);
        var account = f.s.industry;
        assertEquals(12, account.started());
        assertEquals(0, account.active());
        assertEquals(12 * units(ARMOR), account.pending());
        assertTrue(f.link.sent.isEmpty());
        assertPaid(f, 12L * DURATION);
        assertTrue(f.act(Action.PAUSE, -1, null));
        f.link.insertLimit = 17;
        run(f, 1);
        assertTrue(total(f.link.sent) > 0);
        assertTrue(account.pending() > 0);
        assertEquals(12 * units(ARMOR), total(f.link.sent) + account.pending());
        f.link.insertLimit = Long.MAX_VALUE;
        run(f, 4);
        assertExported(f, ARMOR, 12);
        assertEquals(0, account.pending());
        assertPaid(f, 12L * DURATION);
    }

    @Test
    void stockAndPriorityShareNewActiveAndUndeliveredOutputReservations() {
        var product = HelioliftRecipe.find(METALS).outputs().getFirst();
        long threshold = product.amount() + 1;
        var f = start(order(METALS, STOCK, 0, threshold, 1, 2),
                order(METALS, PRIORITY, 0, threshold, 4, 8));
        f.link.offlineStock = true;
        run(f, 2);
        assertNoStart(f);
        f.link.offlineStock = false;
        f.link.insertLimit = 0;
        f.link.sent.put(product.id(), 1L);
        run(f, 1);
        assertEquals(1, f.s.industry.started());
        run(f, DURATION + 2);
        assertEquals(1, f.s.industry.started());
        assertEquals(units(METALS), f.s.industry.pending());
        f.link.insertLimit = 17;
        run(f, 2);
        assertEquals(1, f.s.industry.started());
        assertTrue(f.s.industry.pending() > 0);
        assertEquals(units(METALS) + 1, f.s.industry.pending() + total(f.link.sent));
        f.link.sent.compute(product.id(), (id, n) -> n - 1);
        run(f, 2);
        assertEquals(2, f.s.industry.started());
        assertEquals(1, f.s.industry.active());
        assertPaid(f, DURATION + 2L);
    }

    @Test
    void aSharedByproductCoversAnotherRecipeEvenWhenItWasNotThePriorityTarget() {
        var f = new HelioliftIndustrialFixture(Tier.AB);
        // Cosmic matter makes 163,840,000 mB raw star matter plasma as a byproduct.
        f.start(new Plan("shared", List.of(
                order("stellar_refining", STOCK, 0, 163_840_000L, 0x12),
                order("cosmic_matter", PRIORITY, 0, 1, 0x09))));
        f.link.insertLimit = 0;
        run(f, 1);
        assertEquals(2, f.s.industry.started());
        assertEquals(1, f.s.industry.progress(0));
        assertEquals(0, f.s.industry.progress(1));
        run(f, DURATION + 1);
        assertEquals(2, f.s.industry.started());
        assertEquals(units("cosmic_matter"), f.s.industry.pending());
        f.link.insertLimit = Long.MAX_VALUE;
        run(f, 3);
        assertEquals(0, f.s.industry.pending());
        assertEquals(2, f.s.industry.started());
        assertExported(f, "cosmic_matter", 1);
        assertFalse(f.link.sent.containsKey("gtceu:heavy_lepton_mixture"));
    }

    @Test
    void inventoryPlusReservationsCannotOverflowIntoAnotherShortage() {
        var f = start(order(ARMOR, PRIORITY, 1, Long.MAX_VALUE, 1, 2, 4));
        String id = "gtceu:double_neutronium_plate";
        f.link.sent.put(id, Long.MAX_VALUE);
        f.link.insertLimit = 0;
        run(f, 1);
        assertNoStart(f);
        f.link.sent.put(id, Long.MAX_VALUE - 1);
        run(f, DURATION + 2);
        assertEquals(1, f.s.industry.started());
        assertEquals(units(ARMOR), f.s.industry.pending());
        assertPaid(f, DURATION);
    }

    @Test
    void theFirstLayerStillRequiresEnoughComputeForTheWholePair() {
        var f = start(order("dwarf_matter", BATCHES, 0, 1, 0x05));
        f.link.cwu = 2 * CWU - 1;
        run(f, 2);
        assertNoStart(f);
        assertEquals(0, f.link.debits);
        f.link.cwu++;
        run(f, 1);
        assertEquals(2, f.s.industry.started());
        assertEquals(1, f.s.industry.progress(0));
        assertEquals(1, f.s.industry.progress(2));
        assertPaid(f, 2);
    }

    @Test
    void priorityUsesTheLargestBatchDeficitButNeverDisplacesWorkAlreadyInProgress() {
        // A single metal batch is larger by units, while the armor order lacks two batches.
        var f = start(order("rare_earths", LOOP, 0, 0, 1),
                order(METALS, PRIORITY, 0, 16_777_216L, 2),
                order(ARMOR, PRIORITY, 1, 524_289L, 4));
        f.link.cwu = CWU;
        run(f, 1);
        assertEquals(1, f.s.industry.progress(2));
        assertEquals(1, f.s.industry.started());
        // Another producer fills the target. The reserved batch must still finish.
        f.link.sent.put("gtceu:double_neutronium_plate", 1_048_576L);
        run(f, 1);
        assertEquals(2, f.s.industry.progress(2));
        assertEquals(0, f.s.industry.progress(1));
        run(f, DURATION - 1);
        assertEquals(1, f.s.industry.progress(1));
        assertEquals(0, f.s.industry.progress(0));
        assertEquals(2, f.s.industry.started());
        assertPaid(f, DURATION + 1L);
    }

    @Test
    void aOneTickComputeDipCannotKeepAPriorityPairWaitingBehindStaggeredLoops() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        int duration = HelioliftProgram.Pace.BASE.ticksPerBatch();
        f.start(new Plan("unlock", List.of(order("naquadah", BATCHES, 0, 1, 1))));
        run(f, duration);
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, HelioliftLedger.Control.CAP, 2));
        f.start(new Plan("mixed", List.of(order("dwarf_matter", PRIORITY, 0, 1, 0x09),
                order(METALS, LOOP, 0, 0, 2, 4))));
        f.link.cwu = CWU;
        run(f, 1);
        var state = f.s.industry;
        assertEquals(2, state.progress(1));
        int before = f.star.free();
        f.link.cwu = 2 * CWU;
        run(f, duration - 1);
        assertEquals(0, state.progress(1));
        assertEquals(before, f.star.free(), "a waiting pair only holds space, not quota");
        assertExported(f, METALS, 1);
        run(f, duration);
        assertExported(f, "dwarf_matter", 1);
        assertEquals(before - 2, f.star.free());
        run(f, 1);
        assertEquals(2, state.progress(1));
        assertEquals(2, state.progress(2));
        state.check(f.s.account);
    }

    @Test
    void aPriorityPairWithNoCalibrationOrBlockedRayMustLetOtherWorkStart() {
        for (boolean blockedRay : List.of(false, true)) {
            var f = start(order("dwarf_matter", PRIORITY, 0, 1, 0x05), order(METALS, LOOP, 0, 0, 2, 8));
            f.link.cwu = CWU;
            run(f, 1);
            f.link.cwu = 2 * CWU;
            if (!blockedRay) f.link.inputs.put(HelioliftProgram.MATRIX, 0L);
            f.tick(blockedRay ? f.s.site.all & ~1 : f.s.site.all);
            assertEquals(2, f.s.industry.progress(1));
            assertEquals(1, f.s.industry.progress(3));
            assertTrue(f.s.industry.calibrated().isEmpty());
            assertPaid(f, 3);
        }
    }

    @Test
    void partialSupplyAndAnExternalDeliveryReleaseTheGapWithoutDebitingTheWaitingPair() {
        var f = start(order("dwarf_matter", PRIORITY, 0, 1, 0x05), order(METALS, LOOP, 0, 0, 2, 8));
        f.link.cwu = CWU;
        run(f, 1);
        int quota = f.star.free();
        var inputs = Map.copyOf(f.link.taken);
        f.link.cwu = 2 * CWU;
        run(f, 1);
        assertEquals(0, f.s.industry.progress(3));
        f.link.inputs.put(WATER, 1L);
        f.tick(f.s.site.all & ~8); // no other start, so a partial transfer would be observable
        assertEquals(inputs, f.link.taken);
        assertEquals(0, f.s.industry.held());
        assertEquals(quota, f.star.free());
        assertPaid(f, 3);
        f.link.inputs.remove(WATER);
        f.link.sent.put(HelioliftRecipe.find("dwarf_matter").outputs().getFirst().id(), 1L);
        run(f, 1);
        assertEquals(4, f.s.industry.progress(1));
        assertEquals(1, f.s.industry.progress(3));
        assertTrue(f.s.industry.calibrated().isEmpty());
        assertEquals(quota - 1, f.star.free());
        assertPaid(f, 5);
        f.s.industry.check(f.s.account);
    }

    @Test
    void aRecoveringEnergySupplyLeavesRoomForOtherWorkAlongsideThePriorityPair() {
        var f = start(order("dwarf_matter", PRIORITY, 0, 1, 0x05), order(METALS, LOOP, 0, 0, 2, 8, 16));
        f.link.balance = power(Tier.STANDARD);
        run(f, 1);
        assertEquals(1, f.s.industry.progress(1));
        f.link.balance = power(Tier.STANDARD).multiply(BigInteger.valueOf(3));
        run(f, 1);
        assertEquals(2, f.s.industry.progress(1));
        assertEquals(1, f.s.industry.progress(0));
        assertEquals(1, f.s.industry.progress(2));
        assertPaid(f, 4);
        f.s.industry.check(f.s.account);
    }

    @Test
    void reconsidersTheRemainingDeficitAfterEveryNewGroup() {
        var f = start(order(METALS, PRIORITY, 0, 3L * 16_777_216, 1, 2, 4),
                order(ARMOR, PRIORITY, 1, 2L * 524_288, 8, 16));
        f.link.cwu = 3L * CWU;
        run(f, 1);
        assertEquals(2, f.s.industry.progress(0) + f.s.industry.progress(1) + f.s.industry.progress(2));
        assertEquals(1, f.s.industry.progress(3) + f.s.industry.progress(4));
        assertPaid(f, 3);
    }

    @Test
    void unpoweredOrFullExportGridDoesNotForceAnEmptyJournalEntry() {
        var f = single();
        f.link.insertLimit = 0;
        run(f, DURATION);
        assertTrue(f.s.industry.pending() > 0);
        assertFalse(f.s.industry.tick(f.s, f.s.site.all, f.link, null, () -> fail("idle export")));
        f.link.insertLimit = Long.MAX_VALUE;
        int[] calls = {0};
        assertTrue(f.s.industry.tick(f.s, f.s.site.all, f.link, null, () -> calls[0]++));
        assertEquals(1, calls[0]);
        assertEquals(0, f.s.industry.pending());
    }

    @ParameterizedTest
    @CsvSource({"1,1", "524288,1", "524289,2", "1048576,2", "1048577,3"})
    void amountRoundsUpTheSelectedSecondaryProductAcrossParallelGroups(long target, int batches) {
        var f = start(order(ARMOR, AMOUNT, 1, target, 1, 2, 4, 8, 16, 32));
        run(f, 1);
        assertEquals(batches, f.s.industry.started());
        run(f, DURATION + 2);
        assertEquals(Mode.PAUSED, f.s.industry.mode());
        assertEquals(batches, f.s.industry.started());
        assertEquals(0, f.s.industry.active());
        assertEquals(0, f.s.industry.pending());
        assertExported(f, ARMOR, batches);
        assertPaid(f, (long) batches * DURATION);
    }
}
