package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialSamples;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Industrial;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Pulse;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Stock;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Pace;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.WATER;
import static com.dishanhai.gt_shanhai.network.HelioliftPlanCodec.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftIndustrialCodecTest {
    private static final long ID = 81;
    private static HelioliftIndustrialSamples.Ring ring;

    @BeforeAll static void samples() {
        SharedConstants.tryDetectVersion();
        ring = HelioliftIndustrialSamples.ring();
    }

    private static Industrial roundTrip(View source) {
        var expected = new Reply(true, source);
        var data = encode(ID, expected, true);
        try {
            assertTrue(header(data, RESULT, true));
            assertTrue(data.readableBytes() <= 96 * 1024);
            var actual = decodeReply(data, ID, true);
            assertFalse(data.isReadable());
            assertEquals(expected, actual);
            return actual.view().machine().industrial();
        } finally {
            data.release();
        }
    }

    @Test void resonanceNeedsARealPaymentAndOnlyHistoricReceiptsSurviveUnlinking() {
        var samples = HelioliftIndustrialSamples.resonance();
        var paid = roundTrip(samples.paid());
        assertTrue(paid.harvesterLinked());
        assertEquals(1, paid.paidSlots());
        assertEquals(3, paid.extraWork());
        assertEquals(Pace.BOTH, paid.step().pace());
        var lost = roundTrip(samples.disconnected());
        assertFalse(lost.harvesterLinked());
        assertNull(lost.step().pace());
        assertEquals(paid.step(), lost.lastPaid());
        var resumed = roundTrip(samples.resumed());
        assertEquals(Pace.BASE, resumed.step().pace());
        assertEquals(2, resumed.paidSlots());
        assertEquals(4, resumed.extraWork());
        reject(samples.paid(), new Industrial(1, 3, 0, 0, paid.credit(), false, false, false,
                paid.stock(), paid.step(), paid.lastPaid()));
        reject(samples.paid(), new Industrial(1, 4, 0, 0, paid.credit(), false, false, true,
                paid.stock(), paid.step(), paid.lastPaid()));
        var legacy = new Pulse(1, "READY", 1, 1, 0, Pace.LEGACY, 255, 0, List.of());
        reject(samples.paid(), with(paid, paid.stock(), legacy, legacy));
        assertThrows(IllegalArgumentException.class, () -> new Pulse(2, "READY", 0, 0, 0, Pace.BOTH, 255, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Pulse(1, "READY", 1, 1, 0, null, 255, 0, List.of()));
    }

    @Test void currentInspectionAndLastPaidPulseTravelIndependentlyWithAllEightFaults() {
        var unobserved = roundTrip(ring.unobserved());
        assertNull(unobserved.step());
        assertNull(unobserved.lastPaid());
        var paid = roundTrip(ring.paid());
        assertEquals(8, paid.step().starts());
        assertEquals(0xff, paid.step().openMask());
        assertEquals(paid.step(), paid.lastPaid());
        var blocked = roundTrip(ring.blocked());
        assertEquals(0, blocked.step().parallel());
        assertEquals(0xfc, blocked.step().unknownMask());
        assertEquals(8, blocked.step().issues().size());
        assertEquals(Fault.LENS, blocked.step().issues().getFirst().fault());
        assertEquals(Fault.BLOCKED, blocked.step().issues().get(1).fault());
        assertEquals(Fault.UNLOADED, blocked.step().issues().getLast().fault());
        assertEquals(paid.step(), blocked.lastPaid());
        var stale = roundTrip(ring.stale());
        assertNull(stale.step());
        assertEquals(paid.step(), stale.lastPaid());
        var budget = roundTrip(ring.budget());
        assertEquals("BUDGET", budget.step().condition());
        assertEquals(0xff, budget.step().unknownMask());
        assertEquals(paid.step(), budget.lastPaid());
    }

    @Test void aPausedDeliveryPreservesTheFullWidthReservationsAndSeparateReceipts() {
        var key = "gtceu:cosmic_element";
        long amount = 32_000_000_000L;
        assertEquals(amount, roundTrip(ring.paid()).stock().get(key).reserved());
        var partial = roundTrip(ring.partial());
        assertEquals(8, partial.step().finished());
        assertEquals(0, partial.stock().get(key).reserved());
        assertEquals(amount - 37, partial.stock().get(key).waiting());
        assertEquals(37, partial.stock().get(key).delivered());
        var empty = roundTrip(ring.empty());
        assertEquals(0, empty.step().parallel());
        assertEquals(partial.step(), empty.lastPaid());
        assertEquals(0, empty.stock().get(key).waiting());
        assertEquals(amount, empty.stock().get(key).delivered());
    }

    @Test void unpaidIntakeReturnedInputsAndRetiredWorkSurviveTheWire() {
        var samples = HelioliftIndustrialSamples.receipts();
        var held = roundTrip(samples.held());
        assertNull(held.lastPaid());
        assertEquals(7, held.stock().get(WATER).balance());
        var refunded = roundTrip(samples.refunded());
        assertTrue(samples.refunded().machine().refund());
        assertEquals(7, refunded.stock().get(WATER).returned());
        assertEquals(0, refunded.stock().get(WATER).delivered());
        var retired = roundTrip(samples.retired());
        assertEquals(1, retired.lost());
        assertEquals(1, retired.paidSlots());
        assertEquals(0, retired.done());
    }

    @Test void fullPlanBankWithAllCatalogueMaterialsFitsOneValidatedMachineReply() {
        var view = HelioliftIndustrialSamples.largest();
        assertEquals(-1, view.machine().branches());
        var industrial = fullPlanBank(view);
        assertEquals(31, view.calibrated().size());
        assertEquals(45_433_268_736L, industrial.stock().get("gtceu:raw_star_matter_plasma").delivered());
    }

    @Test void allTwentyOnePaidNodesAndAllCalibrationsFitOneValidatedMachineReply() {
        var view = HelioliftIndustrialSamples.largestUnified();
        assertEquals(0x1f_ffff, view.machine().branches());
        var industrial = fullPlanBank(view);
        assertEquals(51, view.calibrated().size());
        assertTrue(view.calibrated().contains("cosmogenesis_a"));
        assertEquals(46_037_248_512L, industrial.stock().get("gtceu:raw_star_matter_plasma").delivered());
    }

    private static Industrial fullPlanBank(View view) {
        var industrial = roundTrip(view);
        assertEquals(8, view.plans().size());
        view.plans().values().forEach(plan -> {
            assertEquals(24, plan.name().length());
            assertEquals(96, plan.orders().size());
            assertEquals(Long.MAX_VALUE, plan.orders().getLast().target());
        });
        assertEquals(Collections.nCopies(96, view.machine().unified() ? 238 : 239), view.progress());
        assertEquals(96, industrial.step().parallel());
        assertEquals(127, industrial.stock().size());
        assertTrue(industrial.coil() && industrial.sync());
        return industrial;
    }

    private static void reject(View v, Industrial industrial) {
        reject(v, industrial, v.machine().branches(), v.plans(), v.calibrated());
    }

    private static void reject(View v, Industrial industrial, int branches,
                               Map<Integer, Plan> plans, List<String> calibrated) {
        var m = v.machine();
        var state = new HelioliftMachineState(m.target(), m.connection(), m.frame(), m.sampledAt(),
                m.calibrationTarget(), m.paidConstruction(), m.refund(), m.balances(), m.ports(), industrial, branches);
        var invalid = new View(v.system(), v.revision(), v.tier(), v.unlocked(), v.cap(), v.free(), v.export(),
                v.mode(), v.selected(), plans, v.completed(), v.progress(), calibrated, v.limit(),
                v.pending(), state);
        var packet = encode(ID, new Reply(true, invalid), true);
        try {
            assertThrows(IllegalArgumentException.class, () -> decodeReply(packet, ID, true));
        } finally {
            packet.release();
        }
    }

    @Test void legacyMachineCannotClaimSpecialtyPlansOrSamplesAndHighBitsRequireTheirParents() {
        var view = ring.paid();
        var industry = view.machine().industrial();
        assertEquals(-1, view.machine().branches());
        var plans = new HashMap<>(view.plans());
        var order = new Order("ion_sort_a", List.of(new Group(1, 1)), Policy.LOOP, 0, 0);
        assertNull(plans.put(7, new Plan("Specialty", List.of(order))));
        reject(view, industry, -1, plans, view.calibrated());
        var calibrated = new ArrayList<>(view.calibrated());
        calibrated.add("pulsar_a");
        reject(view, industry, -1, view.plans(), calibrated);
        reject(view, industry, 1 << 20, view.plans(), view.calibrated());
    }

    private static Industrial with(Industrial i, Map<String, Stock> stock, Pulse step, Pulse paid) {
        return new Industrial(i.paidSlots(), i.extraWork(), i.done(), i.lost(), i.credit(), i.coil(), i.sync(),
                i.harvesterLinked(), stock, step, paid);
    }

    @Test void selectedPlanCannotLoseItsIndustrialBodyOrARequiredMaterialOrInventDelivery() {
        var view = ring.paid();
        var i = view.machine().industrial();
        reject(view, null);
        var stock = new HashMap<>(i.stock());
        stock.remove(WATER);
        reject(view, with(i, stock, i.step(), i.lastPaid()));
        stock.put(WATER, i.stock().get(WATER));
        var key = "gtceu:cosmic_element";
        var r = stock.get(key);
        stock.put(key, new Stock(r.fluid(), r.received(), r.spent(), r.returned(), r.balance(),
                r.capacity(), r.reserved(), r.waiting(), 1));
        reject(view, with(i, stock, i.step(), i.lastPaid()));
    }

    @Test void unpaidHistoryMissingPaidEvidenceAndMalformedFaultMasksFailTheEntireReply() {
        var running = ring.paid().machine().industrial();
        reject(ring.paid(), with(running, running.stock(), running.step(), null));
        var i = ring.blocked().machine().industrial();
        var p = i.step();
        reject(ring.blocked(), with(i, i.stock(), p, p));
        var missing = new Pulse(p.tick(), p.condition(), 0, 0, 0, null, 0, p.unknownMask(), List.of());
        reject(ring.blocked(), with(i, i.stock(), missing, i.lastPaid()));
        var overlap = new Pulse(p.tick(), p.condition(), 0, 0, 0, null, 0x80, p.unknownMask(), p.issues());
        reject(ring.blocked(), with(i, i.stock(), overlap, i.lastPaid()));
        var excessive = new Pulse(p.tick(), p.condition(), 0, 0, 0, null, 0, p.unknownMask(),
                Collections.nCopies(9, p.issues().getFirst()));
        reject(ring.blocked(), with(i, i.stock(), excessive, i.lastPaid()));
    }
}
