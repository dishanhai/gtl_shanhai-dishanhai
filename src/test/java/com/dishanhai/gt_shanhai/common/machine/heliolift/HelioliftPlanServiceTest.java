package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static org.junit.jupiter.api.Assertions.*;

public class HelioliftPlanServiceTest {
    /** A checked initial O-station projection for the commissioning client and wire tests. */
    public static View initial(Target target, long frame, boolean unified) {
        var price = HelioliftTariff.of(Tier.O);
        var balances = new HashMap<String, Long>();
        for (var supply : LiftSupply.values()) balances.put(supply.getId(), 0L);
        var machine = new HelioliftMachineState(target, target.generation(), frame, 30, 0, 0, false, balances,
                HelioliftMachineStateTest.ports(Tier.O), null, unified ? 0 : -1);
        var view = new View("sol", Math.max(7, target.generation()), Tier.O, 0, price.getSlots(), price.getQuota(), false, "PAUSED", -1,
                Map.of(), List.of(), Collections.nCopies(price.getSlots(), 0), List.of(), "", 0, machine);
        machine.validate(view);
        return view;
    }

    @Test void legacyOperatorSwitchDoesNotDisableAnOwnersUnifiedStationOrEnableCommissionAsAPlanEdit() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        ledger.enabled = true;
        assertTrue(ledger.issue("sol", "alpha", "O"));
        var star = ledger.get("sol");
        var site = new HelioliftSite(HelioliftRegistryTest.WORLD, HelioliftRegistryTest.CENTER, Tier.O, true);
        var owner = UUID.randomUUID();
        assertTrue(ledger.bind(star, 0, site, owner));
        ledger.enabled = false;
        var before = ledger.save();
        assertFalse(apply(ledger, star, owner, star.revision, COMMISSION, -1, null));
        assertFalse(apply(ledger, star, UUID.randomUUID(), star.revision, EXPORT_ON, -1, null));
        assertEquals(before, ledger.save());
        assertTrue(apply(ledger, star, owner, star.revision, EXPORT_ON, -1, null));
        assertTrue(star.station.export);
    }

    private static Plan plan(String key, int mask) {
        return new Plan(key, List.of(new Order(key, List.of(new Group(1, mask)), Policy.BATCHES, 0, 1)));
    }

    @Test void noOtherOwnerStalePacketUnknownRecipeOrOverlappingSlotCanTouchTheAccount() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        var before = f.ledger.save();
        var valid = plan("armor", 1);
        long r = f.star.revision;
        assertFalse(apply(f.ledger, f.star, UUID.randomUUID(), r, SAVE, 0, valid));
        assertFalse(apply(f.ledger, f.star, f.s.owner, r - 1, SAVE, 0, valid));
        assertFalse(f.act(SAVE, 8, valid));
        assertFalse(f.act(SAVE, 0, plan("unknown", 1)));
        assertFalse(f.act(SAVE, 0, plan("electronics", 1)));
        assertFalse(f.act(SAVE, 0, plan("dwarf_matter", 3)));
        assertFalse(f.act(SAVE, 0, new Plan("collision", List.of(valid.orders().getFirst(), valid.orders().getFirst()))));
        assertFalse(f.act(SELECT, 0, valid));
        assertFalse(f.act(SELECT, 0, null));
        assertFalse(f.act(RUN, 0, null));
        assertFalse(f.act(RESET, -1, null));
        assertFalse(f.act(PAUSE, -1, valid));
        assertEquals(before, f.ledger.save());
        assertTrue(f.act(SAVE, 0, valid));
        assertFalse(apply(f.ledger, f.star, f.s.owner, r, SELECT, 0, null));
        assertEquals(r + 1, f.star.revision);
        f.ledger.enabled = false;
        assertFalse(f.act(SELECT, 0, null));
        assertEquals(-1, f.s.industry.selected());
    }

    @Test void viewsAreImmutableAndSessionBoundWhileTicksPreserveTheControlRevision() {
        var f = new HelioliftIndustrialFixture(Tier.AB);
        var session = new UUID(0, 1);
        var initial = view(session, f.star);
        f.start(plan("cosmic_matter", 0x09));
        var running = view(session, f.star);
        assertTrue(running.revision() > initial.revision());
        assertNotEquals(running.revision(), view(new UUID(0, 2), f.star).revision());
        assertTrue(initial.plans().isEmpty());
        assertThrows(UnsupportedOperationException.class, running.plans()::clear);
        f.tick(0xff);
        var current = view(session, f.star);
        assertEquals(running.revision(), current.revision());
        assertEquals(0, running.progress().getFirst());
        assertEquals(1, current.progress().getFirst());
        assertEquals(1, current.progress().get(3));
        assertTrue(running.calibrated().isEmpty());
        assertEquals(List.of("cosmic_matter"), current.calibrated());
        assertEquals(2, running.free() - current.free());
        assertTrue(f.act(DRAIN, -1, null));
        assertTrue(view(session, f.star).revision() > running.revision());
        for (int n = 1; n < 240; n++) f.tick(0xff);
        assertEquals(Mode.PAUSED, f.s.mode());
        assertEquals(List.of(1L), view(session, f.star).completed());
    }

    @Test void completedOrdersStayCompletedAcrossReSelectAndOnlyAnExplicitResetReopensThem() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        var order = plan("armor", 1);
        f.start(order);
        for (int i = 0; i < 240; i++) f.tick(63);
        assertTrue(f.act(SAVE, 1, plan("platinum_group", 2)));
        assertTrue(f.act(SELECT, 1, null));
        assertFalse(f.s.export);
        assertTrue(f.act(SELECT, 0, null));
        assertTrue(f.act(SAVE, 0, order));
        assertFalse(f.act(RUN, -1, null));
        assertTrue(f.act(RESET, -1, null));
        assertTrue(f.act(RUN, -1, null));
        for (int i = 0; i < 240; i++) f.tick(63);
        assertEquals(2, f.star.done());
        assertEquals(1, f.link.taken.get(HelioliftProgram.MATRIX));
        assertFalse(f.act(CLASSIC, -1, null));
        assertTrue(f.act(EXPORT_ON, -1, null));
        f.tick(63);
        assertTrue(f.act(CLASSIC, -1, null));
        assertFalse(f.s.export);
        assertEquals(f.star.price.getQuota() - 2, f.star.free());
        assertEquals(f.ledger.save(), HelioliftLedger.load(f.ledger.save()).save());
    }

    @Test void renamingTheSelectedOrStoredPlanNeverReopensPaidBatchesEvenAfterReload() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        var plan = plan("armor", 1);
        f.start(plan);
        for (int i = 0; i < 240; i++) f.tick(63);
        var before = f.star.free();
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.REFUND, 1));
        assertTrue(f.act(SAVE, 0, new Plan("一期", plan.orders())));
        assertTrue(f.s.export && f.s.refund);
        assertFalse(f.act(RUN, -1, null));
        assertTrue(f.act(SAVE, 1, plan("platinum_group", 2)));
        assertTrue(f.s.export && f.s.refund);
        assertTrue(f.act(SELECT, 1, null));
        assertTrue(f.act(SAVE, 0, new Plan("装甲备料", plan.orders())));
        var reload = HelioliftLedger.load(f.ledger.save());
        var star = reload.get("sol");
        assertTrue(apply(reload, star, f.s.owner, star.revision, SELECT, 0, null));
        assertEquals("装甲备料", star.station.industry.plans.get(0).name());
        assertArrayEquals(new long[]{1}, star.station.industry.counts.get(0));
        assertFalse(apply(reload, star, f.s.owner, star.revision, RUN, -1, null));
        assertEquals(before, star.free());
        assertTrue(reload.control(star, f.s.owner, star.revision, Control.REFUND, 1));
        assertTrue(reload.control(star, f.s.owner, star.revision, Control.EXPORT, 1));
        assertTrue(apply(reload, star, f.s.owner, star.revision, SAVE, 0, plan("armor", 2)));
        assertArrayEquals(new long[]{0}, star.station.industry.counts.get(0));
        assertFalse(star.station.export);
        assertFalse(star.station.refund);
    }

    @Test void aPartialMeReceiptCanBeReturnedAfterReloadButCannotBeSpentOrRefundedTwice() {
        var f = new HelioliftIndustrialFixture(Tier.STANDARD);
        f.link.extractLimit = 7;
        f.start(plan("armor", 1));
        f.tick(63);
        assertEquals(7, f.s.industry.held());
        assertTrue(f.act(PAUSE, -1, null));
        assertFalse(f.act(CLASSIC, -1, null));
        assertFalse(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.UNBIND, 0));
        assertTrue(f.ledger.control(f.star, f.s.owner, f.star.revision, Control.REFUND, 1));
        var restored = HelioliftLedger.load(f.ledger.save());
        var s = restored.get("sol").station;
        assertTrue(s.refund);
        assertEquals(7L, s.industry.held());
        for (int i = 0; i < 2; i++) s.industry.tick(s, 63, f.link, null);
        assertEquals(f.link.taken, f.link.sent);
        assertTrue(s.industry.empty());
        assertEquals(0, s.industry.started());
        assertEquals(0, f.link.debits);
        assertEquals(restored.save(), HelioliftLedger.load(restored.save()).save());
    }
}
