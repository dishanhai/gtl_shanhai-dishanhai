package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.*;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Port;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.PortState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

public class HelioliftMachineStateTest {
    private static final UUID SESSION = UUID.randomUUID();

    static Map<String, Port> ports(Tier tier) {
        var ports = new HashMap<String, Port>();
        for (var role : HelioliftSite.Port.values()) {
            ports.put(role.name(), new Port(PortState.ABSENT, role.host(tier).relative(role.outside), role.outside));
        }
        return ports;
    }

    /** A valid frame for the client connection and packet tests without creating a game world. */
    public static View classic(Target target, long connection, long frame, long sampledAt, long revision) {
        var price = HelioliftTariff.of(Tier.STANDARD);
        var balances = new HashMap<String, Long>();
        for (var key : LiftSupply.values()) balances.put(key.getId(), 0L);
        var state = new HelioliftMachineState(target, connection, frame, sampledAt, 0, 0, false, balances,
                ports(Tier.STANDARD), null);
        return new View("sol", revision, Tier.STANDARD, 0, price.getSlots(), price.getQuota(), false, "PAUSED",
                -1, Map.of(), List.of(), Collections.nCopies(price.getSlots(), 0), List.of(), "", 0, state);
    }

    static View snapshot(Star star, long tick, @Nullable HelioliftIndustrialObservation observation) {
        var s = star.station;
        var target = new Target(SESSION, s.id, s.generation, s.site.dimension, s.site.anchor);
        var state = HelioliftMachineState.project(target, s, tick + 1, tick, ports(star.price.getTier()), observation);
        var view = HelioliftPlanService.view(SESSION, star, state);
        state.validate(view);
        return view;
    }

    static View measure(HelioliftIndustrialFixture f, HelioliftIndustrialObservation observation, long tick) {
        int all = f.s.site.all;
        observation.settle(tick, f.s, all, 0, List.of(), () -> f.tick(all));
        return snapshot(f.star, tick, observation);
    }

    static HelioliftIndustrialFixture start(Tier tier, String recipe, int mask, int batches) {
        var f = new HelioliftIndustrialFixture(tier);
        f.start(new Plan("observe", List.of(new Order(recipe, List.of(new Group(1, mask)), Policy.BATCHES, 0, batches))));
        return f;
    }

    @Test void acceptsAClassicStationWithNoCalibration() {
        var target = new Target(UUID.randomUUID(), UUID.randomUUID(), 1, WORLD, CENTER);
        var view = classic(target, 1, 1, 0, 1);
        view.machine().validate(view);
        assertNull(view.machine().industrial());
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void readsTheActualPartialBuildAndKeepsThePreviousFrameImmutable(Tier tier) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var station = bind(ledger, tier);
        var star = ledger.get("sol");
        var account = station.account;
        assertTrue(account.upgrade(1));
        fund(account);
        var first = snapshot(star, 1, null);
        var eu = LiftSupply.EU;
        long initial = account.balance(eu);
        assertEquals(initial, first.machine().balances().get(eu.getId()));
        assertEquals(station.site.anchor, first.machine().target().anchor());
        assertEquals(1, first.machine().calibrationTarget());
        assertEquals(0, first.machine().paidConstruction());
        assertEquals("UPGRADE", first.mode());
        long actual = account.tick(1L, station.site.all, 0, ignored -> false);
        assertTrue(actual > 0);
        account.pause();
        var next = snapshot(star, 2, null);
        assertEquals("PAUSED", next.mode());
        assertEquals(0, next.unlocked());
        assertEquals(actual, next.machine().paidConstruction());
        assertEquals(initial - actual, next.machine().balances().get(eu.getId()));
        assertEquals(initial, first.machine().balances().get(eu.getId()));
        assertThrows(UnsupportedOperationException.class, () -> next.machine().ports().clear());
        assertThrows(UnsupportedOperationException.class, () -> next.machine().balances().clear());
    }

    private static void reject(View v, HelioliftMachineState state) {
        assertThrows(IllegalArgumentException.class, () -> state.validate(new View(v.system(), v.revision(), v.tier(),
                v.unlocked(), v.cap(), v.free(), v.export(), v.mode(), v.selected(), v.plans(), v.completed(),
                v.progress(), v.calibrated(), v.limit(), v.pending(), state)));
    }

    @Test void rejectsInvalidFramesCalibrationBalancesAndPhysicalPorts() {
        var target = new Target(SESSION, UUID.randomUUID(), 2, WORLD, CENTER);
        var view = classic(target, 2, 1, 0, 2);
        var ports = ports(view.tier());
        var balances = view.machine().balances();
        assertThrows(IllegalArgumentException.class, () -> new Target(SESSION, target.project(), 0, WORLD, CENTER));
        assertThrows(IllegalArgumentException.class, () -> new Target(new UUID(0, 0), target.project(), 1, WORLD, CENTER));
        assertThrows(IllegalArgumentException.class, () -> new Target(SESSION, target.project(), 1, WORLD, CENTER.above(2048)));
        reject(view, classic(target, 1, 1, 0, 2).machine());
        reject(view, classic(target, 2, 0, 0, 2).machine());
        reject(view, classic(target, 2, 1, -1, 2).machine());
        reject(view, new HelioliftMachineState(target, 2, 1, 0, 0, 1, false, balances, ports, null));
        reject(view, new HelioliftMachineState(target, 2, 1, 0, 0, 0, false, Map.of(), ports, null));
        var bad = new HashMap<>(balances);
        bad.put(LiftSupply.EU.getId(), HelioliftLedger.LIMIT);
        reject(view, new HelioliftMachineState(target, 2, 1, 0, 0, 0, false, bad, ports, null));
        var role = HelioliftSite.Port.ENERGY;
        ports.put(role.name(), new Port(PortState.LINKED, role.host(view.tier()), role.outside));
        reject(view, new HelioliftMachineState(target, 2, 1, 0, 0, 0, false, balances, ports, null));
    }

    private static void badReading(View v, Map<String, Stock> stock, Pulse pulse, long ticks) {
        var m = v.machine();
        var i = m.industrial();
        var bad = new Industrial(ticks, i.extraWork(), i.done(), i.lost(), i.credit(), i.coil(), i.sync(),
                i.harvesterLinked(), stock, pulse, pulse);
        reject(v, new HelioliftMachineState(m.target(), m.connection(), m.frame(), m.sampledAt(), m.calibrationTarget(),
                m.paidConstruction(), m.refund(), m.balances(), m.ports(), bad));
    }

    @Test void rejectsMissingStockFalseReceiptsAndImpossibleWorkSamples() {
        var f = start(Tier.AB, "cosmic_matter", 0x09, 1);
        var v = measure(f, new HelioliftIndustrialObservation(), 8);
        var i = v.machine().industrial();
        var stock = new HashMap<>(i.stock());
        var water = stock.remove(WATER);
        badReading(v, stock, i.step(), 2);
        stock.put(WATER, new Stock(false, water.received(), water.spent(), 0, 0, 0, 0, 0, 0));
        badReading(v, stock, i.step(), 2);
        stock.put(WATER, new Stock(true, water.received(), 0, 0, water.received(), 0, 0, 0, 0));
        badReading(v, stock, i.step(), 2);
        stock.put(WATER, water);
        var output = HelioliftRecipe.find("cosmic_matter").outputs().getFirst();
        var product = stock.get(output.id());
        stock.put(output.id(), new Stock(output.fluid(), product.received(), product.spent(), 0, 0,
                product.capacity(), output.amount() * 2, 0, 0));
        badReading(v, stock, i.step(), 2);
        badReading(v, i.stock(), i.step(), 3);
        var pace = HelioliftProgram.Pace.LEGACY;
        badReading(v, i.stock(), new Pulse(9, "READY", 2, 2, 0, pace, 255, 0, List.of()), 2);
        badReading(v, i.stock(), new Pulse(6, "READY", 2, 2, 0, pace, 255, 0, List.of()), 2);
        badReading(v, i.stock(), new Pulse(8, "READY", 2, 2, 1, pace, 255, 0, List.of()), 2);
        badReading(v, i.stock(), new Pulse(8, "OWNER", 2, 2, 0, pace, 0, 255, List.of()), 2);
        badReading(v, i.stock(), new Pulse(8, "READY", 2, 2, 0, pace, 254, 1, List.of()), 2);
        assertThrows(UnsupportedOperationException.class, () -> i.stock().clear());
        assertThrows(UnsupportedOperationException.class, () -> i.step().issues().clear());
    }

    @Test void differentPlansRetainStockHistoryButNotThePreviousPlansPulse() {
        var f = start(Tier.STANDARD, "armor", 1, 1);
        var obs = new HelioliftIndustrialObservation();
        for (int i = 1; i < HelioliftTariff.DURATION; i++) f.tick(f.s.site.all);
        var before = measure(f, obs, HelioliftTariff.DURATION).machine().industrial();
        assertNotNull(before.lastPaid());
        var product = HelioliftRecipe.find("armor").outputs().getFirst();
        var next = new Plan("separation", List.of(new Order("platinum_group", List.of(new Group(1, 2)),
                Policy.BATCHES, 0, 1)));
        assertTrue(f.act(SAVE, 1, next));
        assertTrue(f.act(SELECT, 1, null));
        obs.changed(f.s);
        var after = snapshot(f.star, HelioliftTariff.DURATION + 1, obs);
        var i = after.machine().industrial();
        assertNull(i.lastPaid());
        assertNull(i.step());
        assertEquals(List.of(0L), after.completed());
        assertEquals(1, i.done());
        var row = i.stock().get(product.id());
        assertEquals(before.stock().get(product.id()), row);
        assertEquals(product.amount(), row.delivered());
        var forged = new HashMap<>(i.stock());
        forged.put(product.id(), new Stock(false, row.received(), row.spent(), 0, 0, row.capacity(), 0, 0,
                row.delivered() + 1));
        badReading(after, forged, null, i.paidSlots());
    }
}
