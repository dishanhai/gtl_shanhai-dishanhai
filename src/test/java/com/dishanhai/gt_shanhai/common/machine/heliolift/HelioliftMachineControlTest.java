package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercise both server dispatch paths below the live player, world access and persistence checks. */
class HelioliftMachineControlTest {
    private final HelioliftLedger ledger = new HelioliftLedger(UUID.randomUUID());
    private final HelioliftLedger.Station station = bind(ledger, Tier.STANDARD);
    private final HelioliftLedger.Star star = ledger.get("sol");

    private boolean setting(UUID sender, long expected, Action action, int value) {
        return ledger.control(star, sender, expected, machineControl(action), controlValue(action, value));
    }

    private boolean setting(Action action, int value) {
        return setting(station.owner, star.revision, action, value);
    }

    private boolean act(Action action) {
        return apply(ledger, star, station.owner, star.revision, action, -1, null);
    }

    @ParameterizedTest
    @CsvSource({
            "CAP,        2, CAP,     2",
            "UPGRADE,    3, UPGRADE, 3",
            "REFUND_ON, -1, REFUND,  1",
            "REFUND_OFF,-1, REFUND,  0",
            "RELINK,    -1, RELINK,  0"
    })
    void onlyTheOwnerAtTheCurrentRevisionCanChangeEachSetting(Action action, int value, Control control, int scalar) {
        assertTrue(action.extended());
        assertTrue(action.valid(value, null));
        assertEquals(control, machineControl(action));
        assertEquals(scalar, controlValue(action, value));
        if (action == REFUND_OFF) assertTrue(setting(REFUND_ON, -1));
        long revision = star.revision;
        var before = ledger.save().copy();
        assertFalse(apply(ledger, star, station.owner, revision, action, value, null));
        assertFalse(setting(UUID.randomUUID(), revision, action, value));
        assertFalse(setting(station.owner, revision - 1, action, value));
        ledger.enabled = false;
        assertFalse(setting(action, value));
        assertFalse(act(EXPORT_ON));
        ledger.enabled = true;
        assertEquals(before, ledger.save());

        assertTrue(setting(action, value));
        assertEquals(revision + 1, star.revision);
        var after = ledger.save().copy();
        assertFalse(setting(station.owner, revision, action, value));
        assertFalse(apply(ledger, star, station.owner, revision, EXPORT_ON, -1, null));
        assertEquals(after, ledger.save());
    }

    @Test void neitherRouteAcceptsAStationObjectRetainedAcrossALedgerReload() {
        var snapshot = ledger.save().copy();
        var restored = HelioliftLedger.load(snapshot.copy());
        var current = restored.get(star.system);
        assertEquals(station.id, current.station.id);
        assertEquals(star.revision, current.revision);
        assertFalse(restored.control(star, station.owner, star.revision, machineControl(CAP), controlValue(CAP, 1)));
        assertFalse(apply(restored, star, station.owner, star.revision, EXPORT_ON, -1, null));
        assertEquals(snapshot, ledger.save());
        assertEquals(snapshot, restored.save());
        assertTrue(apply(restored, current, station.owner, current.revision, EXPORT_ON, -1, null));
        assertTrue(current.station.export);
        assertFalse(station.export);
    }

    @Test void onlyFiveSettingsAreExposedAndTheStationStillEnforcesPhysicalLimits() {
        var settings = EnumSet.of(CAP, UPGRADE, REFUND_ON, REFUND_OFF, RELINK);
        for (var action : Action.values()) {
            assertEquals(settings.contains(action) || action == COMMISSION, action.extended());
            if (!settings.contains(action)) assertThrows(IllegalArgumentException.class, () -> machineControl(action));
        }
        var before = ledger.save().copy();
        assertTrue(CAP.valid(96, null));
        assertFalse(setting(CAP, 96));
        assertTrue(UPGRADE.valid(96, null));
        assertFalse(setting(UPGRADE, 96));
        assertEquals(before, ledger.save());
        assertTrue(setting(CAP, 0));
        assertEquals(0, station.account.getCap());
        assertTrue(setting(CAP, star.price.getSlots()));
        assertEquals(star.price.getSlots(), station.account.getCap());
        assertEquals(0, station.account.getUnlocked());
        assertFalse(act(RUN));
    }

    @Test void aPausedCalibrationKeepsItsPaidWorkAndCanResumeOnlyAtTheSameAbsoluteTarget() {
        install(station, 1);
        var account = station.account;
        assertTrue(setting(UPGRADE, 3));
        fund(account);
        long draw = account.tick(account.getLastStep() + 1, station.site.all, 0, n -> false);
        assertTrue(draw > 0);
        long paid = account.getPaidConstruction();
        assertEquals(star.price.powerBill(1) + draw, paid);
        assertTrue(act(PAUSE));
        var paused = ledger.save().copy();
        assertFalse(act(RUN));
        assertFalse(act(DRAIN));
        assertFalse(act(CLASSIC));
        assertFalse(setting(UPGRADE, 2));
        assertEquals(0, account.tick(account.getLastStep() + 1, station.site.all, 0, n -> false));
        assertEquals(paused, ledger.save());

        assertTrue(setting(REFUND_ON, -1));
        assertTrue(setting(UPGRADE, 3));
        assertFalse(station.refund);
        assertEquals(Mode.UPGRADE, station.mode());
        assertEquals(3, account.getTarget());
        assertEquals(paid, account.getPaidConstruction());
        assertEquals(draw, account.tick(account.getLastStep() + 1, station.site.all, 0, n -> false));
        assertEquals(paid + draw, account.getPaidConstruction());
    }

    @Test void refundAndExportAreIndependentAndRelinkCannotInvalidateAnOutstandingReceipt() {
        install(station, 1);
        assertFalse(apply(ledger, star, UUID.randomUUID(), star.revision, RUN, -1, null));
        assertTrue(act(RUN));
        assertFalse(setting(REFUND_ON, -1));
        assertFalse(setting(RELINK, -1));
        var exchange = station.exchange;
        int water = LiftSupply.WATER.ordinal();
        var intake = exchange.begin(station, Flow.SUPPLY, water, 1);
        assertTrue(exchange.finish(station, intake, 1));
        assertTrue(act(PAUSE));
        assertTrue(act(EXPORT_ON));
        assertTrue(setting(REFUND_ON, -1));
        assertTrue(act(EXPORT_OFF));
        assertTrue(station.refund);
        assertTrue(act(EXPORT_ON));
        assertTrue(setting(REFUND_OFF, -1));
        assertTrue(station.export);
        assertFalse(station.refund);

        assertTrue(setting(REFUND_ON, -1));
        var receipt = exchange.begin(station, Flow.REFUND, water, 1);
        var pending = ledger.save().copy();
        assertFalse(setting(RELINK, -1));
        assertFalse(setting(REFUND_OFF, -1));
        assertFalse(act(EXPORT_OFF));
        assertFalse(act(RUN));
        assertEquals(pending, ledger.save());
        assertTrue(exchange.finish(station, receipt, 0));
        long revision = star.revision;
        long generation = station.generation;
        assertTrue(setting(RELINK, -1));
        assertEquals(revision + 1, station.connection);
        assertEquals(generation, station.generation);
        assertFalse(station.export);
        assertFalse(station.refund);
        assertFalse(exchange.finish(station, receipt, 1));
        assertEquals(1, station.account.balance(LiftSupply.WATER));
        assertEquals(ledger.save(), HelioliftLedger.load(ledger.save()).save());
    }

    @Test void industrialSelectionBlocksClassicUpgradeAndNeitherRouteCanInterfereWithSettlement() {
        install(station, 1);
        var plan = new Plan("armor", List.of(new Order("armor", List.of(new Group(1, 1)), Policy.BATCHES, 0, 1)));
        assertTrue(apply(ledger, star, station.owner, star.revision, SAVE, 0, plan));
        assertTrue(apply(ledger, star, station.owner, star.revision, SELECT, 0, null));
        assertFalse(setting(UPGRADE, 2));
        assertFalse(ledger.control(star, station.owner, star.revision, Control.RUN, 0));
        assertTrue(setting(REFUND_ON, -1));
        assertTrue(act(RUN));
        assertFalse(station.refund);
        assertEquals(Mode.PAUSED, station.account.getMode());
        assertEquals(Mode.RUN, station.mode());
        assertFalse(setting(REFUND_ON, -1));
        assertFalse(setting(RELINK, -1));

        var link = new HelioliftIndustrialFixture.FakeLink();
        assertTrue(setting(CAP, 0));
        station.industry.tick(station, station.site.all, link, link);
        assertEquals(0, link.debits);
        assertEquals(0, station.industry.started());
        assertTrue(setting(CAP, 1));
        long revision = star.revision;
        var callbacks = new AtomicInteger();
        assertTrue(station.industry.tick(station, station.site.all, link, link, () -> {
            callbacks.incrementAndGet();
            assertTrue(station.industry.settling);
            assertFalse(setting(CAP, 0));
            assertFalse(act(PAUSE));
        }));
        assertEquals(1, callbacks.get());
        assertEquals(revision, star.revision);
        assertEquals(1, station.industry.active());
        assertEquals(1, link.debits);
        assertTrue(act(PAUSE));
        assertFalse(act(CLASSIC));
        assertTrue(act(DRAIN));
        assertEquals(Mode.DRAIN, station.mode());
        assertEquals(Mode.PAUSED, station.account.getMode());
    }
}
