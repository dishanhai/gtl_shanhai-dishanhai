package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.snapshot;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftResonanceTest {
    private static final GlobalPos HARVESTER = GlobalPos.of(Level.NETHER, new BlockPos(60, 80, -120));

    private static Plan plan(int slots, int batches) {
        var beams = groups(Tier.O, slots, 1);
        return new Plan("Metals", List.of(new Order("foundry_metals", beams, Policy.BATCHES, 0, batches)));
    }

    @ParameterizedTest
    @CsvSource({"false,false,BASE,120", "true,false,MILLENNIUM,80", "false,true,HARVESTER,80", "true,true,BOTH,60"})
    void allNinetySixSlotsFinishExactlyOnceAndPayOnlyActualTicks(boolean millennium, boolean harvesting,
                                                                  Pace expected, int duration) {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        if (harvesting) assertTrue(f.ledger.linkHarvester(f.star, OWNER, HARVESTER));
        f.start(plan(96, 96));
        var dedicated = new FakeLink();
        if (!millennium) dedicated.cwu = 0;
        var source = new HelioliftWork.Linked(f.link, dedicated, () -> harvesting);
        var state = f.s.industry;
        var obs = new HelioliftIndustrialObservation();
        Runnable work = () -> state.tick(f.s, f.s.site.all, f.link, source);
        obs.settle(1, f.s, 255, 0, List.of(), work);
        var first = snapshot(f.star, 1, obs).machine().industrial();
        assertEquals(expected, first.step().pace());
        assertEquals(duration, expected.ticksPerBatch());
        assertEquals(96, first.step().starts());
        assertEquals(harvesting, first.harvesterLinked());
        for (int tick = 2; tick < duration; tick++) work.run();
        assertEquals(0, f.star.done());
        assertTrue(f.link.sent.isEmpty());
        for (int i = 0; i < 96; i++) assertEquals(240 - expected.work(), state.progress(i));
        obs.settle(duration, f.s, 255, 0, List.of(), work);
        var last = snapshot(f.star, duration, obs).machine().industrial();
        assertEquals(96, last.step().finished());
        assertEquals(96, last.done());
        assertEquals(96L * duration, last.paidSlots());
        assertEquals(96L * 240, last.paidSlots() + last.extraWork());
        assertEquals(Map.of("foundry_metals", 96L), state.totals.completed);
        assertEquals(state.totals.produced(), f.link.sent);
        assertEquals(96L * water(Tier.O), f.link.taken.get(WATER));
        assertEquals(2L, f.link.taken.get(STABILIZER));
        assertEquals(last.paidSlots() * CWU, (millennium ? dedicated : f.link).computed);
        assertEquals(0, (millennium ? f.link : dedicated).computed);
        assertEquals(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(last.paidSlots())), f.link.spent);
        var saved = f.ledger.save();
        work.run();
        assertEquals(saved, f.ledger.save());
        assertEquals(saved, HelioliftLedger.load(saved).save());
    }

    @ParameterizedTest
    @CsvSource({"c3,0", "c4,8", "c5,32", "c6,96"})
    void millenniumResearchRatingsOnlyAdmitWholeAffordableSlots(String node, int slots) {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        f.start(plan(96, 96));
        var provider = new FakeLink();
        provider.cwu = MillenniumTech.before(node).research(node).cwu(true);
        var source = new HelioliftWork.Linked(null, provider, () -> false);
        f.s.industry.tick(f.s, 255, f.link, source);
        assertEquals(slots, f.s.industry.active());
        assertEquals(slots * CWU, provider.computed);
        assertEquals(slots * 3, f.s.industry.atRisk());
        assertEquals(slots * water(Tier.O), f.link.taken.getOrDefault(WATER, 0L));
        assertEquals(slots, f.s.industry.totals.ticks);
        f.s.industry.check(f.s.account);
    }

    @Test void onlyTheSuccessfulFullPaymentDeterminesSpeedAndARefusalRefundsEnergy() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        assertTrue(f.ledger.linkHarvester(f.star, OWNER, HARVESTER));
        f.start(plan(1, 2));
        var star = new AtomicBoolean();
        var dedicated = new FakeLink();
        var source = new HelioliftWork.Linked(f.link, dedicated, star::get);
        var state = f.s.industry;
        assertEquals(Long.MAX_VALUE, source.quote());
        dedicated.refuseCompute = true;
        state.tick(f.s, 1, f.link, source);
        assertEquals(1, f.link.refunds);
        assertEquals(0, f.link.computed);
        assertEquals(0, state.started());
        assertEquals(BigInteger.ZERO, f.link.spent);
        assertEquals(0, state.totals.extraWork);
        dedicated.refuseCompute = false;
        dedicated.cwu = CWU - 1;
        state.tick(f.s, 1, f.link, source);
        assertEquals(Pace.BASE, state.lastPace());
        assertEquals(2, state.progress(0));
        star.set(true);
        state.tick(f.s, 1, f.link, source);
        assertEquals(Pace.HARVESTER, state.lastPace());
        assertEquals(5, state.progress(0));
        dedicated.cwu = Long.MAX_VALUE;
        state.tick(f.s, 0, f.link, source);
        assertEquals(5, state.progress(0));
        state.tick(f.s, 1, f.link, source);
        assertEquals(Pace.BOTH, state.lastPace());
        assertEquals(9, state.progress(0));
        star.set(false);
        state.tick(f.s, 1, f.link, source);
        assertEquals(Pace.MILLENNIUM, state.lastPace());
        assertEquals(12, state.progress(0));
        assertEquals(4, state.totals.ticks);
        assertEquals(8, state.totals.extraWork);
        assertEquals(2 * CWU, dedicated.computed);
        assertEquals(2 * CWU, f.link.computed);
        assertEquals(water(Tier.O), f.link.taken.get(WATER));
        state.check(f.s.account);
    }

    @Test void ringMovesTogetherAcrossChangesInPaceAndPaysForOnlyOneFinalPointPerBeam() {
        var f = HelioliftIndustrialSamples.startUnifiedRing();
        assertTrue(f.ledger.linkHarvester(f.star, OWNER, HARVESTER));
        var state = f.s.industry;
        var totals = state.totals;
        long ticks = totals.ticks;
        long extra = totals.extraWork;
        long water = f.link.taken.get(WATER);
        int done = totals.done;
        var spent = f.link.spent;
        var harvesting = new AtomicBoolean();
        var dedicated = new FakeLink();
        var source = new HelioliftWork.Linked(null, dedicated, harvesting::get);
        f.tick(255);
        assertEquals(8 * water(Tier.O), f.link.taken.get(WATER) - water);
        assertEquals(1L, totals.calibrations.get("cosmic_torrent"));
        var inputs = Map.copyOf(f.link.taken);
        state.tick(f.s, 127, f.link, source);
        assertEquals(0, dedicated.computed);
        for (int tick = 0; tick < 79; tick++) state.tick(f.s, 255, f.link, source);
        for (int beam = 0; beam < 8; beam++) assertEquals(239, state.progress(beam));
        assertEquals(done, totals.done);
        assertEquals(f.ledger.save(), HelioliftLedger.load(f.ledger.save()).save());
        harvesting.set(true);
        dedicated.refuseCompute = true;
        state.tick(f.s, 255, f.link, source);
        assertEquals(1, f.link.refunds);
        assertEquals(8 * 239, state.atRisk());
        dedicated.refuseCompute = false;
        state.tick(f.s, 255, f.link, source);
        assertEquals(Pace.BOTH, state.lastPace());
        assertEquals(0, state.active());
        assertEquals(done + 8, totals.done);
        assertEquals(1L, totals.completed.get("cosmic_torrent"));
        assertEquals(8 * 81, totals.ticks - ticks);
        assertEquals(8 * (240 - 81), totals.extraWork - extra);
        assertEquals(8 * 80 * CWU, dedicated.computed);
        assertEquals(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(8 * 81)), f.link.spent.subtract(spent));
        assertEquals(inputs, f.link.taken);
        assertEquals(totals.produced(), f.link.sent);
        state.check(f.s.account);
    }

    @Test void anExtraWorkReceiptCannotPayForTwoStartsWithOneSlotTick() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        f.start(plan(2, 2));
        f.tick(3);
        assertEquals(4, f.s.industry.atRisk());
        var saved = f.ledger.save();
        var costs = station(saved, 0).getCompound("Industry").getCompound("Costs");
        costs.putLong("Paid", 1);
        costs.putLong("UnifiedPaid", 1);
        costs.putLong("ExtraWork", 3);
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(saved));
        assertTrue(f.act(HelioliftPlanService.Action.PAUSE, -1, null));
        assertTrue(f.ledger.control(f.star, OWNER, f.star.revision, Control.RETIRE, 0));
        assertTrue(f.ledger.control(f.star, OWNER, f.star.revision, Control.UNBIND, 0));
        var archived = HelioliftLedger.load(f.ledger.save()).get("sol").industrialHistory;
        assertEquals(2, archived.ticks);
        assertEquals(2, archived.extraWork);
        assertEquals(4, archived.lostWork);
        assertEquals(f.link.spent, archived.energy(f.star.price));
    }

    @Test void overlappingRoutesNeverStackAQuoteOrSpendTheSameReservationTwice() {
        var provider = new FakeLink();
        provider.cwu = 2 * CWU;
        var source = new HelioliftWork.Linked(provider, provider, () -> true);
        assertEquals(2 * CWU, source.quote());
        assertFalse(source.commit(3 * CWU));
        assertTrue(source.commit(CWU));
        assertEquals(Pace.BOTH, source.pace());
        assertFalse(source.commit(CWU));
        assertEquals(CWU, provider.computed);
        assertEquals(CWU, source.quote());
        assertTrue(source.commit(CWU));
        assertEquals(2 * CWU, provider.computed);
        assertEquals(0, source.quote());
    }

    @Test void oldPartlyPaidWorkKeepsItsBillAndNeverPrechargesTheNextBatch() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        f.start(plan(1, 2));
        f.tick(1);
        var old = f.ledger.save();
        var industry = station(old, 0).getCompound("Industry");
        industry.getIntArray("Work")[0] = 239;
        var costs = industry.getCompound("Costs");
        costs.remove("ExtraWork");
        costs.putLong("Paid", 239);
        costs.putLong("UnifiedPaid", 239);
        var ledger = HelioliftLedger.load(old);
        assertEquals(old, ledger.save());
        var s = ledger.get("sol").station;
        assertTrue(ledger.linkHarvester(ledger.get("sol"), OWNER, HARVESTER));
        var source = new HelioliftWork.Linked(null, f.link, () -> true);
        s.industry.tick(s, 1, f.link, source);
        assertEquals(1, s.industry.totals.done);
        assertEquals(0, s.industry.progress(0));
        assertEquals(0, s.industry.totals.extraWork);
        assertEquals(240 * CWU, s.industry.totals.computation());
        assertEquals(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(240)), s.industry.totals.energy(s.industry.price));
        assertEquals(water(Tier.O), f.link.taken.get(WATER));
        s.industry.tick(s, 1, f.link, source);
        assertEquals(4, s.industry.progress(0));
        assertEquals(3, s.industry.totals.extraWork);
        assertEquals(2 * water(Tier.O), f.link.taken.get(WATER));
        var saved = ledger.save();
        assertEquals(saved, HelioliftLedger.load(saved).save());
        station(saved, 0).getCompound("Industry").getCompound("Costs").putLong("ExtraWork", 4);
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(saved));
    }

    @Test void legacyStationsRemainAtOneProgressPerPaidTickAndRejectBonusReceipts() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        assertFalse(f.ledger.linkHarvester(f.star, OWNER, HARVESTER));
        f.start(plan(1, 1));
        var source = new HelioliftWork.Linked(null, f.link, () -> true);
        f.s.industry.tick(f.s, 1, f.link, source);
        assertEquals(Pace.LEGACY, f.s.industry.lastPace());
        assertEquals(1, f.s.industry.progress(0));
        var saved = f.ledger.save();
        var industry = station(saved, 0).getCompound("Industry");
        industry.getCompound("Costs").putLong("ExtraWork", 1);
        industry.getIntArray("Work")[0] = 2;
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(saved));
    }

    @Test void resonanceBelongsToOneOwnerAndOneProjectAcrossSaveUnlinkAndClosure() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var first = ledger.commission(new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER);
        var second = ledger.commission(new HelioliftSite(OTHER, CENTER, Tier.O, true), OWNER);
        assertNotNull(first);
        assertNotNull(second);
        var other = UUID.randomUUID();
        assertFalse(ledger.linkHarvester(first, other, HARVESTER));
        long revision = first.revision;
        assertTrue(ledger.linkHarvester(first, OWNER, HARVESTER));
        assertEquals(revision + 1, first.revision);
        assertFalse(ledger.linkHarvester(first, OWNER, HARVESTER));
        assertFalse(ledger.linkHarvester(first, OWNER, GlobalPos.of(Level.END, BlockPos.ZERO)));
        assertFalse(ledger.linkHarvester(second, OWNER, HARVESTER));
        assertFalse(ledger.linkHarvester(first, other, null));
        var saved = ledger.save();
        var restored = HelioliftLedger.load(saved);
        assertEquals(saved, restored.save());
        assertSame(restored.get(first.system), restored.linkedTo(HARVESTER));
        station(saved, 1).put("Harvester", station(saved, 0).getCompound("Harvester").copy());
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(saved));
        station(saved, 1).putString("Harvester", "damaged");
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(saved));
        assertTrue(ledger.linkHarvester(first, OWNER, null));
        assertTrue(ledger.linkHarvester(second, OWNER, HARVESTER));
        assertTrue(ledger.control(second, OWNER, second.revision, Control.UNBIND, 0));
        assertNull(ledger.linkedTo(HARVESTER));
        assertTrue(ledger.linkHarvester(first, OWNER, HARVESTER));
    }

    private static CompoundTag station(CompoundTag ledger, int index) {
        return ledger.getList("SingleStars", Tag.TAG_COMPOUND).getCompound(index).getCompound("Station");
    }
}
