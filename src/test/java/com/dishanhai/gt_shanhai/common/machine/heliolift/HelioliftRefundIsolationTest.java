package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPorts.Connection;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftRefundIsolationTest {
    @TempDir Path directory;

    @BeforeAll static void version() { SharedConstants.tryDetectVersion(); }

    /** Leave real classic balances across the transition, including the grade of water used by classic jobs. */
    private static Station prepare(HelioliftStore store) {
        store.begin();
        var s = bind(store.ledger, Tier.STANDARD);
        var star = store.ledger.get("sol");
        var a = s.account;
        assertTrue(a.upgrade(1));
        while (a.getMode() == HelioliftAccount.Mode.UPGRADE) {
            fund(a);
            assertTrue(HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, null) > 0);
        }
        if (a.balance(EU) > 0) a.refund(EU, a.balance(EU));
        assertTrue(store.ledger.control(star, OWNER, star.revision, Control.RUN, 0));
        var line = new Connection(store, s, 1);
        assertEquals(1, line.supply(PLATINUM, 1, false));
        assertEquals(5, line.supply(WATER, 5, false));
        assertEquals(64, line.supply(EU, 64, false));
        assertTrue(store.ledger.control(star, OWNER, star.revision, Control.PAUSE, 0));
        assertTrue(store.ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
        return s;
    }

    private static final class Sink implements IEnergyContainer {
        long received;
        int changes;
        void setChanged() { changes++; }
        @Override public boolean inputsEnergy(Direction side) { return side == Direction.WEST; }
        @Override public long getInputAmperage() { return 4; }
        @Override public long getInputVoltage() { return 16; }
        @Override public long changeEnergy(long amount) { return 0; }
        @Override public long getEnergyCapacity() { return 64; }
        @Override public long getEnergyStored() { return received; }
        @Override public long acceptEnergyFromNetwork(Direction side, long volts, long amps) {
            received += volts * amps;
            return amps;
        }
    }

    private static void assertBlocked(HelioliftStore store, Station s, Connection line, Sink sink) {
        long receipt = s.exchange.watermark();
        for (var key : List.of(PLATINUM, WATER, EU)) {
            assertEquals(0, line.refund(key, Long.MAX_VALUE, true));
            assertEquals(0, line.refund(key, Long.MAX_VALUE, false));
        }
        assertEquals(0, new HelioliftPorts.Energy(() -> line).changeEnergy(-16));
        HelioliftWork.returnEnergy(store, s, sink, sink::setChanged);
        assertEquals(0, sink.received);
        assertEquals(0, sink.changes);
        assertEquals(receipt, s.exchange.watermark());
        assertEquals(1, s.account.balance(PLATINUM));
        assertEquals(5, s.account.balance(WATER));
        assertEquals(64, s.account.balance(EU));
    }

    @Test void authorizedClassicRefundSurvivesReloadWithoutIndustrialData() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            prepare(store);
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(directory)) {
            var s = store.ledger.get("sol").station;
            assertEquals(-1, s.industry.selected());
            assertTrue(s.industry.plans.isEmpty());
            assertTrue(s.refund);
            var line = new Connection(store, s, 2);
            assertEquals(1, line.refund(PLATINUM, 1, false));
            assertEquals(5, line.refund(WATER, 5, false));
            var sink = new Sink();
            HelioliftWork.returnEnergy(store, s, sink, sink::setChanged);
            assertEquals(64, sink.received);
            assertEquals(1, sink.changes);
            assertTrue(s.account.empty());
            store.checkpoint();
            store.seal();
        }
    }

    @Test void meReturnsNeverReleaseLegacyBalancesAndBothModeChangesRevokePermission() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = prepare(store);
            var ledger = store.ledger;
            var star = ledger.get("sol");
            var old = new Connection(store, s, 2);
            var sink = new Sink();
            assertEquals(1, old.refund(PLATINUM, 1, true));
            var plan = new Plan("Test", List.of(new Order("armor", List.of(new Group(1, 1)), Policy.BATCHES, 0, 1)));
            assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, plan));
            assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SELECT, 0, null));
            assertFalse(s.refund);
            assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, RUN, -1, null));
            var me = new FakeLink();
            me.refuseDebit = true;
            store.industrial(s, s.site.all, me, me);
            assertTrue(s.industry.held() > 0);
            assertTrue(me.taken.containsKey(HelioliftProgram.WATER));
            assertTrue(me.taken.containsKey(HelioliftProgram.MATRIX));
            assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, PAUSE, -1, null));
            store.industrial(s, s.site.all, me, null);
            assertTrue(me.sent.isEmpty());
            assertFalse(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, CLASSIC, -1, null));
            assertTrue(ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            assertBlocked(store, s, old, sink);
            store.industrial(s, s.site.all, me, null);
            assertEquals(me.taken, me.sent);
            assertTrue(s.industry.empty());
            assertBlocked(store, s, old, sink);

            assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, CLASSIC, -1, null));
            assertFalse(s.refund);
            assertBlocked(store, s, old, sink);
            assertTrue(ledger.control(star, OWNER, star.revision, Control.RELINK, 0));
            assertTrue(ledger.control(star, OWNER, star.revision, Control.REFUND, 1));
            assertEquals(0, old.refund(PLATINUM, 1, false));
            var fresh = new Connection(store, s, 3);
            assertEquals(1, fresh.refund(PLATINUM, 1, false));
            assertEquals(5, fresh.refund(WATER, 5, false));
            assertEquals(-16, new HelioliftPorts.Energy(() -> fresh).changeEnergy(-16));
            HelioliftWork.returnEnergy(store, s, sink, sink::setChanged);
            assertEquals(48, sink.received);
            assertEquals(1, sink.changes);
            assertTrue(s.account.empty());
            store.industrial(s, s.site.all, me, null);
            assertEquals(me.taken, me.sent);
            store.checkpoint();
            store.seal();
        }
    }
}
