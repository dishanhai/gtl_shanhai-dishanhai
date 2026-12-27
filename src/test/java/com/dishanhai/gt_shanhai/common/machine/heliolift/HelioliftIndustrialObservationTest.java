package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Reading;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Fault;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Issue;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineStateTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.DURATION;
import static org.junit.jupiter.api.Assertions.*;

/** Uses the real scheduler and ledger. Only external ME, power and CWU receipts come from the test link. */
class HelioliftIndustrialObservationTest {
    private static void control(HelioliftIndustrialFixture f, Control action, int value) {
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, action, value));
    }

    @Test void ringCountsEightPaidSlotsPerTickButOneBatchAndOneReservationPerProduct() {
        var f = start(Tier.O, "stellar_torrent", 0xff, 1);
        var obs = new HelioliftIndustrialObservation();
        f.link.insertLimit = 0;
        var idle = snapshot(f.star, 0, obs).machine().industrial();
        assertNull(idle.step());
        assertNull(idle.lastPaid());
        assertEquals(0, idle.paidSlots());
        var running = measure(f, obs, 1).machine().industrial();
        assertEquals(1, f.link.debits);
        assertEquals(8, running.step().parallel());
        assertEquals(8, running.step().starts());
        assertEquals(0, running.step().finished());
        assertEquals(52, running.credit());
        assertTrue(running.coil() && running.sync());
        assertEquals(8 * water(Tier.O), running.stock().get(WATER).spent());
        for (String id : List.of(COIL, MATRIX, SYNC, STABILIZER)) assertEquals(1, running.stock().get(id).spent());
        var products = HelioliftRecipe.find("stellar_torrent").outputs();
        for (var product : products) {
            var line = running.stock().get(product.id());
            assertTrue(line.fluid());
            assertEquals(sample(product), line.spent());
            assertEquals(product.amount(), line.reserved());
            assertEquals(0, line.waiting());
            assertEquals(0, line.delivered());
        }
        for (int i = 2; i < DURATION; i++) f.tick(f.s.site.all);
        var blocked = measure(f, obs, DURATION);
        var done = blocked.machine().industrial();
        assertEquals("PAUSED", blocked.mode());
        assertTrue(blocked.limit().endsWith(".output"));
        assertEquals(List.of(1L), blocked.completed());
        assertEquals(8, done.done());
        assertEquals(8, done.step().finished());
        assertEquals(0, done.step().starts());
        assertEquals(8L * DURATION, done.paidSlots());
        assertEquals(power(Tier.O).multiply(BigInteger.valueOf(done.paidSlots())), f.link.spent);
        assertEquals(CWU * done.paidSlots(), f.link.computed);
        assertEquals(48_000_000_000L, blocked.pending());
        assertEquals(DURATION, f.link.debits);
        f.link.insertLimit = 37;
        var partial = measure(f, obs, DURATION + 1);
        var transfer = partial.machine().industrial();
        assertEquals(blocked.completed(), partial.completed());
        assertEquals(blocked.free(), partial.free());
        assertEquals(0, transfer.step().parallel());
        assertEquals(done.step(), transfer.lastPaid());
        assertEquals(done.paidSlots(), transfer.paidSlots());
        for (var product : products) {
            var line = transfer.stock().get(product.id());
            assertEquals(0, line.reserved());
            assertEquals(product.amount() - 37, line.waiting());
            assertEquals(37, line.delivered());
            assertEquals(line.delivered(), f.link.sent.get(product.id()));
        }
        f.link.insertLimit = Long.MAX_VALUE;
        var empty = measure(f, obs, DURATION + 2);
        assertEquals(0, empty.pending());
        assertTrue(empty.limit().isEmpty());
        assertEquals(done.paidSlots(), empty.machine().industrial().paidSlots());
        assertEquals(DURATION, f.link.debits);
        assertTrue(f.act(RESET, -1, null));
        obs.changed(f.s);
        var reset = snapshot(f.star, DURATION + 3, obs);
        assertEquals(List.of(0L), reset.completed());
        assertEquals(8, reset.machine().industrial().done());
        assertEquals(empty.machine().industrial().stock(), reset.machine().industrial().stock());
        assertTrue(f.act(CLASSIC, -1, null));
        obs.changed(f.s);
        assertNull(snapshot(f.star, DURATION + 4, obs).machine().industrial());
        assertNull(obs.lastPaid(DURATION + 4));
    }

    @Test void pausedReturnsOfUnspentInputsDoNotCountAsProductionOrDelivery() {
        var f = start(Tier.STANDARD, "armor", 1, 1);
        var obs = new HelioliftIndustrialObservation();
        f.link.refuseCompute = true;
        var declined = measure(f, obs, 50);
        var held = declined.machine().industrial();
        assertTrue(declined.limit().endsWith(".cwu"));
        assertEquals(0, held.step().parallel());
        assertNull(held.lastPaid());
        assertEquals(0, held.paidSlots());
        assertEquals(0, f.link.computed);
        assertEquals(BigInteger.ZERO, f.link.spent);
        assertEquals(1, f.link.refunds);
        assertEquals(water(Tier.STANDARD), held.stock().get(WATER).balance());
        assertEquals(0, held.stock().get(WATER).spent());
        assertTrue(f.act(PAUSE, -1, null));
        control(f, Control.REFUND, 1);
        obs.changed(f.s);
        var returned = measure(f, obs, 51);
        assertTrue(returned.machine().refund());
        assertEquals("PAUSED", returned.mode());
        assertEquals(declined.free(), returned.free());
        assertEquals(0, returned.machine().industrial().paidSlots());
        assertEquals(f.link.taken, f.link.sent);
        f.link.sent.forEach((id, n) -> {
            var row = returned.machine().industrial().stock().get(id);
            assertEquals(n, row.returned());
            assertEquals(0, row.balance());
            assertEquals(0, row.delivered());
            assertEquals(0, row.reserved());
        });
    }

    @Test void capControlInvalidatesTheCurrentSampleWhileDrainOnlyFinishesExistingWork() {
        var f = start(Tier.STANDARD, "dwarf_matter", 5, 2);
        var obs = new HelioliftIndustrialObservation();
        var first = measure(f, obs, 1);
        var pulse = first.machine().industrial().step();
        assertEquals(2, pulse.parallel());
        assertEquals(pulse, obs.step(2));
        assertNull(obs.step(3));
        assertNull(obs.step(0));
        assertNull(obs.lastPaid(0));
        control(f, Control.CAP, 1);
        obs.changed(f.s);
        var capped = snapshot(f.star, 1, obs);
        assertNull(capped.machine().industrial().step());
        assertEquals(pulse, capped.machine().industrial().lastPaid());
        var blocked = measure(f, obs, 2);
        assertTrue(blocked.limit().endsWith(".cap"));
        assertTrue(snapshot(f.star, 4, obs).limit().isEmpty());
        assertEquals(0, blocked.machine().industrial().step().parallel());
        assertEquals(first.progress(), blocked.progress());
        assertTrue(f.act(PAUSE, -1, null));
        obs.changed(f.s);
        obs.idle(3, f.s, Condition.UNCHECKED);
        var pause = snapshot(f.star, 3, obs);
        assertTrue(pause.limit().isEmpty());
        assertEquals(pulse, pause.machine().industrial().lastPaid());
        assertNull(pause.machine().industrial().step());
        control(f, Control.CAP, 2);
        assertTrue(f.act(DRAIN, -1, null));
        obs.changed(f.s);
        var drain = measure(f, obs, 4);
        assertEquals("DRAIN", drain.mode());
        assertEquals(0, drain.machine().industrial().step().starts());
        for (int i = 3; i < DURATION; i++) f.tick(f.s.site.all);
        var done = measure(f, obs, DURATION + 2);
        assertEquals("PAUSED", done.mode());
        assertEquals(List.of(1L), done.completed());
        assertEquals(2, done.machine().industrial().step().finished());
        assertEquals(2L * DURATION, done.machine().industrial().paidSlots());
        assertEquals(first.free(), done.free());
        control(f, Control.RELINK, 0);
        obs.changed(f.s);
        var relink = snapshot(f.star, DURATION + 3, obs).machine();
        assertTrue(relink.connection() > first.machine().connection());
        assertNull(relink.industrial().lastPaid());
        assertEquals(done.machine().industrial().paidSlots(), relink.industrial().paidSlots());
    }

    @Test void blockedLensAndUnknownPathUseTheRealProbeAndNeverInventAWorkStep() {
        var f = start(Tier.STANDARD, "dwarf_matter", 5, 1);
        var obs = new HelioliftIndustrialObservation();
        var first = measure(f, obs, 9).machine().industrial().step();
        var issues = new ArrayList<Issue>();
        var lens = f.s.site.layout.beams().getFirst().source();
        var path = f.s.site.layout.beams().get(2).path().getFirst();
        var optics = f.s.site.observe((pos, isLens) -> pos.equals(lens) ? Reading.BLOCKED
                : pos.equals(path) ? Reading.UNKNOWN : Reading.CLEAR, issues::add);
        obs.settle(10, f.s, optics.open(), optics.unknown(), issues, () -> f.tick(optics.open()));
        issues.clear();
        var blocked = snapshot(f.star, 10, obs);
        var pulse = blocked.machine().industrial().step();
        assertEquals(0, pulse.parallel());
        assertEquals(4, pulse.unknownMask());
        assertEquals(List.of(new Issue(0, Fault.LENS, lens), new Issue(2, Fault.UNLOADED, path)), pulse.issues());
        assertTrue(blocked.limit().endsWith(".beam"));
        assertEquals(first, blocked.machine().industrial().lastPaid());
        obs.idle(11, f.s, Condition.BUDGET);
        var budget = snapshot(f.star, 11, obs);
        assertEquals(f.s.site.all, budget.machine().industrial().step().unknownMask());
        assertTrue(budget.limit().endsWith(".budget"));
        obs.idle(12, f.s, Condition.SHELL);
        var shell = snapshot(f.star, 12, obs);
        assertEquals("SHELL", shell.machine().industrial().step().condition());
        assertTrue(shell.limit().endsWith(".site"));
        assertTrue(shell.machine().industrial().step().issues().isEmpty());
        assertThrows(IllegalStateException.class, () -> obs.settle(13, f.s, f.s.site.all, 0, List.of(),
                () -> { throw new IllegalStateException("declined"); }));
        assertNull(obs.step(13));
        assertEquals(first, obs.lastPaid(13));
        assertEquals(1, f.link.debits);
        var recovered = measure(f, obs, 14);
        assertTrue(recovered.limit().isEmpty());
        assertEquals(2, recovered.machine().industrial().step().parallel());
        assertEquals(4, recovered.machine().industrial().paidSlots());
    }

    @Test void rebootKeepsMaterialReceiptsAndRetiredWorkButNoRuntimeSample() {
        var f = start(Tier.STANDARD, "platinum_group", 1, 2);
        var obs = new HelioliftIndustrialObservation();
        measure(f, obs, 1);
        measure(f, obs, 2);
        assertTrue(f.act(PAUSE, -1, null));
        control(f, Control.RETIRE, 0);
        obs.changed(f.s);
        var serialized = f.ledger.save();
        var retired = snapshot(f.star, 3, obs);
        var history = retired.machine().industrial();
        assertEquals(1, history.lost());
        assertEquals(2, history.paidSlots());
        assertEquals(0, history.done());
        assertFalse(history.coil());
        assertTrue(history.stock().values().stream().allMatch(s -> s.reserved() == 0 && s.delivered() == 0));
        assertEquals(serialized, f.ledger.save());
        var loaded = HelioliftLedger.load(serialized);
        var after = snapshot(loaded.get("sol"), 0, null).machine().industrial();
        assertEquals(history.paidSlots(), after.paidSlots());
        assertEquals(history.stock(), after.stock());
        assertNull(after.step());
        assertNull(after.lastPaid());
        assertEquals(serialized, loaded.save());
    }
}
