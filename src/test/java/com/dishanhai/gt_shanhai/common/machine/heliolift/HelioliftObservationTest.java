package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

public class HelioliftObservationTest {
    @TempDir Path directory;
    @BeforeAll static void version() { SharedConstants.tryDetectVersion(); }

    private static final class Meter implements HelioliftWork.Computation {
        long supply = 352;
        int quotes, requests, declines;
        @Override public long quote() { quotes++; return supply; }
        @Override public boolean commit(long amount) { requests++; return requests > declines; }
    }

    private static final UUID SESSION = UUID.randomUUID();

    private static void installWithJournal(HelioliftStore store, HelioliftLedger.Station s, int target) {
        var a = s.account;
        while (a.getUnlocked() < target) {
            assertTrue(a.upgrade(Math.min(target, a.getPrice().nextLimit(a.getUnlocked()))));
            while (a.getMode() == Mode.UPGRADE) {
                fund(a);
                for (int i = 0; i < 20 && a.getMode() == Mode.UPGRADE; i++)
                    assertTrue(HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, null) > 0);
            }
        }
        assertTrue(a.getLastStep() <= store.sequence());
    }

    static HelioliftStatus status(HelioliftLedger.Star star, Sample sample, long tick) {
        var s = star.station;
        var query = new Query(5, 9, s.site.anchor);
        var ports = new HashMap<String, Port>();
        for (var role : HelioliftSite.Port.values())
            ports.put(role.name(), new Port(PortState.ABSENT, s.site.ports.get(role).subtract(CENTER), role.outside));
        return new HelioliftStatus(query, View.FRESH, HelioliftStatusService.project(SESSION, tick + 1, tick,
                true, star, sample, ports, null));
    }

    public static HelioliftStatus example(Tier tier, boolean building) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var s = bind(ledger, tier);
        if (building) assertTrue(s.account.upgrade(6));
        else {
            install(s, s.account.getPrice().getSlots());
            assertTrue(s.account.start(false));
            fund(s.account);
            s.account.tick(s.account.getLastStep() + 1, s.site.all, 352, n -> true);
        }
        var observation = new HelioliftObservation();
        return status(ledger.get("sol"), observation.read(1, s.site.all), 1);
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void physicalBindingRangeAndPrivateRead(Tier tier) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var s = bind(ledger, tier);
        var other = UUID.randomUUID();
        var pos = s.site.anchor;
        var original = ledger.save();
        assertSame(ledger.get("sol"), HelioliftStatusService.match(ledger, WORLD, pos, OWNER, false));
        assertNull(HelioliftStatusService.match(ledger, OTHER, pos, OWNER, true));
        assertNull(HelioliftStatusService.match(ledger, WORLD, pos, other, false));
        assertSame(ledger.get("sol"), HelioliftStatusService.match(ledger, WORLD, pos, other, true));
        assertNull(HelioliftStatusService.match(ledger, WORLD, pos, other, false)); // revoked
        assertNull(HelioliftStatusService.match(ledger, WORLD, CENTER.offset(s.site.layout.beams().get(0).path().get(0)), OWNER, false));
        assertNull(HelioliftStatusService.match(ledger, WORLD, pos.east(256), OWNER, false));
        assertTrue(HelioliftStatusService.inRange(pos, pos.getX() + 12.5, pos.getY() + .5, pos.getZ() + .5));
        assertFalse(HelioliftStatusService.inRange(pos, pos.getX() + 12.500001, pos.getY() + .5, pos.getZ() + .5));
        var console = CENTER.offset(s.site.layout.controller());
        assertEquals(console, s.site.controller);
        assertSame(ledger.get("sol"), HelioliftStatusService.match(ledger, WORLD, console, OWNER, false));
        assertNull(HelioliftStatusService.match(ledger, OTHER, console, OWNER, true));
        assertNull(HelioliftStatusService.match(ledger, WORLD, console, other, false));
        assertNull(HelioliftStatusService.match(ledger, WORLD, console.east().below(2), OWNER, true));
        assertNull(HelioliftStatusService.match(ledger, WORLD, console.east(), OWNER, true));
        assertNull(HelioliftStatusService.match(ledger, WORLD, pos.offset(0, 1, 6), OWNER, true));
        for (var point : new BlockPos[]{console, pos}) {
            double x = point.getX() + .5, y = point.getY() + .5, z = point.getZ() + .5;
            assertTrue(HelioliftStatusService.inRange(point, x + 12, y, z));
            assertFalse(HelioliftStatusService.inRange(point, x + 12.0001, y, z));
            assertTrue(s.site.inControlRange(x + 8, y, z));
            assertFalse(s.site.inControlRange(x + 8.0001, y, z));
            assertFalse(s.site.inControlRange(x + 6, y + 6, z));
        }
        assertFalse(s.site.inControlRange(CENTER.getX() + .5, CENTER.getY() + .5, CENTER.getZ() + .5));
        assertEquals(original, ledger.save());
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void immutableAndAllPhysicalOptics(Tier tier) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var s = bind(ledger, tier);
        var observation = new HelioliftObservation();
        var initial = status(ledger.get("sol"), observation.read(10, s.site.all), 10);
        assertNull(initial.detail().sample().step());
        assertThrows(UnsupportedOperationException.class, () -> initial.detail().jobs().clear());
        assertThrows(UnsupportedOperationException.class, () -> initial.detail().ports().clear());
        for (int i = 0; i < s.site.layout.beams().size(); i++) {
            var beam = s.site.layout.beams().get(i);
            var cells = new ArrayList<>(beam.path());
            cells.add(beam.source());
            cells.add(beam.sink());
            for (BlockPos cell : cells) {
                var issues = new ArrayList<Issue>();
                var optics = s.site.observe((point, lens) -> point.equals(cell) ? HelioliftSite.Reading.BLOCKED :
                        HelioliftSite.Reading.CLEAR, issues::add);
                assertEquals(s.site.all ^ (1 << i), optics.open());
                assertEquals(List.of(new Issue(i, beam.path().contains(cell) ? Fault.BLOCKED : Fault.LENS, cell)), issues);
                issues.clear();
                var unseen = s.site.observe((point, lens) -> point.equals(cell) ? HelioliftSite.Reading.UNKNOWN :
                        HelioliftSite.Reading.CLEAR, issues::add);
                assertEquals(1 << i, unseen.unknown());
                assertEquals(List.of(new Issue(i, Fault.UNLOADED, cell)), issues);
            }
        }
        assertTrue(s.account.upgrade(1));
        assertEquals(Mode.PAUSED, initial.detail().mode());
        assertNull(initial.detail().calibration().quote());
        observation.idle(10, Condition.UNLOADED, s.site.all, false);
        assertEquals(Kind.NONE, observation.read(10, s.site.all).step().kind());
        assertNull(observation.read(12, s.site.all).step());
    }

    @Test void segmentAndTargetAreDistinctAndFinalDebitIsOnce() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            var star = store.ledger.get("sol");
            var a = s.account;
            var obs = new HelioliftObservation();
            assertTrue(a.upgrade(8));
            var quote = status(star, obs.read(1, 255), 1).detail().calibration().quote();
            assertEquals(0, quote.segment());
            assertEquals(636087173120L, quote.segmentDueEU());
            assertEquals(60662, quote.segmentMaterials().get(TITANIUM.getId()).required());
            assertFalse(quote.segmentMaterials().containsKey(SENSOR.getId()));
            assertEquals(32, quote.targetMaterials().get(SENSOR.getId()).shortage());
            a.pause();
            installWithJournal(store, s, 24);
            a.limit(0);
            assertTrue(a.upgrade(25));
            a.deposit(EU, 1);
            obs.settle(2, store, s, 254, 0, List.of(), true, null);
            assertTrue(obs.read(2, 255).limits().contains(Limit.NEED_ALL_PATHS));
            obs.settle(3, store, s, 255, 0, List.of(), true, null);
            assertEquals(List.of(Limit.BUILD_MATERIAL), obs.read(3, 255).limits());
            quote = status(star, obs.read(3, 255), 3).detail().calibration().quote();
            assertEquals(6, quote.segmentMaterials().get(SCHEELITE.getId()).shortage());
            assertEquals(301989888000L, quote.targetDueEU());
            for (var key : LiftSupply.values()) if (key != EU && a.room(key) > 0) a.deposit(key, a.room(key));
            long tick = 4;
            long due = a.getPrice().powerBill(25);
            while (a.getPaidConstruction() < due - 1) {
                long next = Math.min(a.room(EU), due - 1 - a.getPaidConstruction() - a.balance(EU));
                if (next > 0) a.deposit(EU, next);
                obs.settle(++tick, store, s, 255, 0, List.of(), true, null);
                assertTrue(tick < 1000);
            }
            assertEquals(24, a.getUnlocked());
            a.deposit(EU, 1);
            obs.settle(++tick, store, s, 255, 0, List.of(), true, null);
            var detail = status(star, obs.read(tick, 255), tick).detail();
            assertEquals(AutoPause.TARGET_REACHED, detail.sample().autoPause());
            assertEquals(Mode.PAUSED, detail.mode());
            assertEquals(new Step(tick, Kind.BUILD, 0, 0, 0, 1, 0, 0), detail.sample().step());
            assertEquals(8185834373120L, detail.calibration().paidConstruction());
            assertNull(detail.calibration().quote());
            obs.idle(++tick, Condition.UNCHECKED, 255, true);
            assertEquals(0, obs.read(tick,255).step().eu());
            assertEquals(detail.sample().step(), obs.read(tick,255).lastPaid());
        }
    }

    @Test void limitsAreMeasuredOnTheSuccessfulSelectionAndDoNotPreventFallback() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            var a = s.account;
            installWithJournal(store, s, 96);
            a.start(false);
            a.limit(0);
            fund(a);
            var obs = new HelioliftObservation();
            var meter = new Meter();
            obs.settle(1, store, s, 255, 0, List.of(), true, meter);
            assertEquals(List.of(Limit.CAP), obs.read(1,255).limits());
            assertEquals(0, meter.quotes);
            a.limit(96);
            obs.settle(2, store, s, 255, 0, List.of(), true, null);
            assertEquals(8, obs.read(2,255).step().parallel());
            assertEquals(List.of(Limit.CWU_ROUTE), obs.read(2,255).limits());
            meter.declines = 1;
            obs.settle(3, store, s, 255, 0, List.of(), true, meter);
            var result = obs.read(3,255);
            assertEquals(95, result.step().parallel());
            assertEquals(348, result.step().cwu());
            assertTrue(result.limits().contains(Limit.CWU_DECLINED));
            assertEquals(2, meter.requests);
            assertEquals(2, meter.quotes);
            assertEquals(348L, status(store.ledger.get("sol"), result, 3).detail().receipt().accepted());
            obs.settle(4, store, s, 255, 0, List.of(), false, null);
            assertEquals(List.of(Limit.REGISTRY), obs.read(4,255).limits());
            assertEquals(0, obs.read(4,255).step().parallel());
            a.check();
        }
    }

    @Test void nickelBackpressureSeparatesTransitAndRealReceipt() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            var star = store.ledger.get("sol");
            var a = s.account;
            installWithJournal(store, s, 96);
            a.start(false);
            var obs = new HelioliftObservation();
            var meter = new Meter();
            for (int i=1;i<=480;i++) {
                fund(a);
                obs.settle(i, store, s, 255, 0, List.of(), true, meter);
            }
            assertEquals(192, a.getDone());
            assertTrue(store.ledger.control(star,OWNER,1,Control.EXPORT,1));
            var link = new HelioliftPorts.Connection(store,s,481);
            assertEquals(64,link.collect(LiftProduct.IRON,64,false));
            assertEquals(16,link.collect(LiftProduct.COPPER,16,false));
            var ticket = store.intent(s,HelioliftExchange.Flow.PRODUCT,LiftProduct.NICKEL.ordinal(),48,0);
            var held = status(star,obs.barrier(Condition.RECOVERY,255),481).detail();
            var nickel = held.products().get("gtceu:raw_nickel");
            assertEquals(48,nickel.inTransit());
            assertEquals(9168,nickel.waiting());
            assertNull(held.receipt().accepted());
            store.finish(s,ticket,47);
            store.finish(s,ticket,47);
            fund(a);
            obs.settle(481,store,s,255,0,List.of(),true,meter);
            var full = status(star,obs.read(481,255),481).detail();
            assertEquals(List.of(Limit.OUTPUT),full.sample().limits());
            assertEquals(9169,full.products().get("gtceu:raw_nickel").waiting());
            assertEquals(47L,full.receipt().accepted());
            assertEquals(1,link.collect(LiftProduct.NICKEL,1,true));
            assertEquals(47,a.exported(LiftProduct.NICKEL));
            assertEquals(1,link.collect(LiftProduct.NICKEL,1,false));
            obs.settle(482,store,s,255,0,List.of(),true,meter);
            assertEquals(1,obs.read(482,255).step().newStarts());
            assertTrue(store.ledger.control(star,OWNER,2,Control.PAUSE,0));
            assertTrue(store.ledger.control(star,OWNER,3,Control.RELINK,0));
            assertNull(s.exchange.receipt(s.connection));
            assertEquals(0,link.collect(LiftProduct.NICKEL,1,false));
            a.check();
        }
    }

    @Test void trace239WithBlockedBeamsDrainAndNoDuplicateComputation() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            store.begin();
            var s = bind(store.ledger, Tier.O);
            var star = store.ledger.get("sol");
            var a = s.account;
            installWithJournal(store, s, 96);
            assertTrue(a.start(false));
            var obs = new HelioliftObservation();
            var meter = new Meter();
            for (int i=1;i<=239;i++) {
                fund(a);
                obs.settle(i, store, s, 255, 0, List.of(), true, meter);
            }
            var paid = status(star, obs.read(239,255), 239).detail();
            assertEquals(96, paid.sample().step().parallel());
            long seq = store.sequence();
            var before = store.ledger.save();
            for (int i=240;i<=269;i++) {
                obs.settle(i, store, s, 0, 0, List.of(), false, null);
                assertEquals(List.of(Limit.NO_OPEN_PATH), status(star, obs.read(i,255), i).detail().sample().limits());
            }
            assertEquals(before, store.ledger.save());
            assertEquals(seq, store.sequence());
            assertEquals(239, meter.requests);
            obs.settle(270, store, s, 254, 0, List.of(), true, meter);
            var partial = status(star, obs.read(270,255), 270).detail();
            assertEquals(84, partial.sample().step().finished());
            assertEquals(List.of(Limit.JOB_PATH), partial.sample().limits());
            assertEquals(12, partial.totals().active());
            for (int i=0;i<96;i+=8) assertEquals(paid.jobs().get(i),partial.jobs().get(i));
            assertTrue(a.start(true));
            obs.invalidate();
            assertNull(obs.read(270,255).step());
            assertNull(obs.barrier(Condition.DISABLED,255).step());
            obs.settle(271, store, s, 1, 0, List.of(), true, meter);
            var end = status(star, obs.read(271,255), 271).detail();
            assertEquals(AutoPause.DRAIN_COMPLETE, end.sample().autoPause());
            assertEquals(12, end.sample().step().finished());
            assertEquals(691104, end.totals().free());
            assertEquals(24, end.totals().credit());
            assertEquals(80530636800L, a.getRunningEu());
            assertEquals(153600L, a.getWaterSpent());
            assertEquals(84480L, a.getComputationSpent());
            assertEquals(241, meter.requests);
            assertEquals(meter.requests, meter.quotes);
            assertEquals(6144, end.products().get(LiftProduct.IRON.getId()).waiting());
            assertEquals(4608, end.products().get(LiftProduct.NICKEL.getId()).waiting());
            assertEquals(1536, end.products().get(LiftProduct.COPPER.getId()).waiting());
            assertEquals(96, paid.totals().active());
            assertEquals(0, paid.products().get(LiftProduct.IRON.getId()).waiting());
        }
    }
}
