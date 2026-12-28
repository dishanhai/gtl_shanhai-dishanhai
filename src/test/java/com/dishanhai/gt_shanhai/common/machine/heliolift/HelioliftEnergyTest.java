package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.gregtechceu.gtceu.api.GTValues;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.DURATION;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftEnergyTest {
    private static final BigInteger OPV = BigInteger.valueOf(GTValues.VA[GTValues.OpV]);
    private static final BigInteger MAX = BigInteger.valueOf(GTValues.VA[GTValues.MAX]);

    private static HelioliftLedger station(int slots) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        ledger.enabled = true;
        assertTrue(ledger.issue("sol", "alpha", "G"));
        var star = ledger.get("sol");
        assertTrue(ledger.bind(star, 0, new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER));
        for (int target : HelioliftUpgrades.MILESTONES) {
            install(star.station, target);
            if (target == slots) break;
        }
        assertEquals(slots, star.station.account.getUnlocked());
        return ledger;
    }

    private static Order batch(String id, int mask) {
        return new Order(id, List.of(new Group(1, mask)), Policy.BATCHES, 0, 1);
    }

    private static void run(HelioliftLedger ledger, Order... orders) {
        var star = ledger.get("sol");
        var plan = new Plan("Energy", List.of(orders));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, plan));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SELECT, 0, null));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, EXPORT_ON, -1, null));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, RUN, -1, null));
    }

    private static void tick(HelioliftLedger ledger, FakeLink link, int ticks) {
        var station = ledger.get("sol").station;
        for (int i = 0; i < ticks; i++) station.industry.tick(station, station.site.all, link, link);
    }

    @Test void quotesUseOpVPerBeamAndLeaveAllThreeOriginalTariffsIntact() {
        assertEquals(OPV, HelioliftEnergy.perSlot(Tier.O, true));
        assertEquals(MAX, HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(4)));
        for (var tier : Tier.values()) assertEquals(power(tier), HelioliftEnergy.perSlot(tier, false));
    }

    @Test void insufficientEuAndRejectedComputationKeepTheSameInputsAndDoNotAccrueWork() {
        var ledger = station(6);
        run(ledger, batch("refractory_metals", 1));
        var link = new FakeLink();
        var star = ledger.get("sol");
        var state = star.station.industry;
        int quota = star.free();
        link.balance = OPV.subtract(BigInteger.ONE);
        tick(ledger, link, 1);
        assertTrue(link.taken.isEmpty());
        assertEquals(0, link.debits);
        link.balance = OPV;
        link.refuseCompute = true;
        tick(ledger, link, 1);
        assertEquals(OPV, link.balance);
        assertEquals(1, link.refunds);
        assertEquals(BigInteger.ZERO, link.spent);
        assertEquals(0, state.totals.ticks);
        assertFalse(state.totals.save().contains("UnifiedPaid"));
        assertEquals(quota, star.free());
        var held = Map.copyOf(link.taken);
        assertEquals(water(Tier.O), held.get(WATER));
        assertEquals(held, state.inputs);
        var restored = HelioliftLedger.load(ledger.save());
        link.refuseCompute = false;
        link.extractLimit = 0;
        tick(restored, link, 1);
        var resumed = restored.get("sol").station.industry;
        assertEquals(held, link.taken);
        assertTrue(resumed.inputs.isEmpty());
        assertEquals(quota - 1, restored.get("sol").free());
        assertEquals(1, resumed.progress(0));
        assertEquals(OPV, resumed.totals.energy(resumed.price));
        assertEquals(BigInteger.ZERO, link.balance);
        assertEquals(CWU, link.computed);
    }

    @Test void partialTransferOnlyChargesThePreviouslyRunningBeam() {
        var ledger = station(6);
        run(ledger, batch("refractory_metals", 1), batch("platinum_group", 2));
        var link = new FakeLink();
        link.balance = OPV;
        tick(ledger, link, 1);
        var state = ledger.get("sol").station.industry;
        assertEquals(1, state.active());
        link.balance = OPV.multiply(BigInteger.valueOf(3));
        link.extractLimit = 1;
        tick(ledger, link, 1);
        assertEquals(1, state.held());
        assertEquals(2, state.progress(0));
        assertEquals(0, state.progress(1));
        assertEquals(OPV.multiply(BigInteger.TWO), link.spent);
        assertEquals(2 * CWU, link.computed);
        assertEquals(link.spent, state.totals.energy(state.price));
        link.extractLimit = Long.MAX_VALUE;
        tick(ledger, link, 1);
        assertEquals(0, state.held());
        assertEquals(3, state.progress(0));
        assertEquals(1, state.progress(1));
        assertEquals(2 * water(Tier.O), link.taken.get(WATER));
        assertEquals(BigInteger.ZERO, link.balance);
        assertEquals(4 * CWU, link.computed);
        assertEquals(link.spent, state.totals.energy(state.price));
        assertEquals(ledger.save(), HelioliftLedger.load(ledger.save()).save());
    }

    @Test void mixedOrdersPayOnlySelectedBeamsAndFullRingNeedsTwoMaxAmpsEvenAfterReload() {
        var ledger = station(96);
        var link = new FakeLink();
        run(ledger, batch("refractory_metals", 1));
        tick(ledger, link, DURATION);
        var first = link.spent;
        run(ledger, batch("dwarf_matter", 0x09), batch("armor", 0x02));
        link.balance = OPV.multiply(BigInteger.TWO).subtract(BigInteger.ONE);
        tick(ledger, link, 1);
        var state = ledger.get("sol").station.industry;
        assertEquals(0, state.progress(0));
        assertEquals(1, state.progress(1));
        assertEquals(first.add(OPV), link.spent);
        link.balance = BigInteger.TEN.pow(20);
        tick(ledger, link, DURATION);
        run(ledger, batch("cosmic_matter", 0x09), batch("cosmic_metals", 0x02));
        tick(ledger, link, DURATION);
        run(ledger, batch("stellar_confinement", 0x1b));
        var before = link.spent;
        tick(ledger, link, DURATION);
        assertEquals(MAX.multiply(BigInteger.valueOf(DURATION)), link.spent.subtract(before));
        run(ledger, batch("stellar_torrent", 0xff));
        var ring = MAX.multiply(BigInteger.TWO);
        link.balance = ring.subtract(BigInteger.ONE);
        before = link.spent;
        tick(ledger, link, 1);
        assertEquals(before, link.spent);
        assertEquals(0, state.active());
        link.balance = ring.multiply(BigInteger.valueOf(DURATION));
        tick(ledger, link, DURATION - 1);
        assertEquals(ring, link.balance);
        var restored = HelioliftLedger.load(ledger.save());
        tick(restored, link, 1);
        assertEquals(BigInteger.ZERO, link.balance);
        var totals = restored.get("sol").station.industry.totals;
        assertEquals(1 + 3 + 3 + 4 + 8, totals.done);
        assertEquals(totals.done * DURATION, totals.ticks);
        assertEquals(link.spent, totals.energy(HelioliftTariff.of(Tier.O)));
        assertEquals(OPV.multiply(BigInteger.valueOf(totals.ticks)), link.spent);
        assertEquals(totals.ticks * CWU, link.computed);
        assertEquals(totals.done * water(Tier.O), link.taken.get(WATER));
        assertEquals(totals.produced(), link.sent);
    }
}
