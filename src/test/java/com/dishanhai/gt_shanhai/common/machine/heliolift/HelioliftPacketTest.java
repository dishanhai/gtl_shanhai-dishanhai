package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftExchange.Flow;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftPacketTest {
    private static final long OPV = GTValues.V[GTValues.OpV];
    private static final long MAX = GTValues.V[GTValues.MAX];
    @TempDir Path directory;

    private static Station unified(HelioliftStore store) {
        var ledger = store.ledger;
        ledger.enabled = true;
        assertTrue(ledger.issue("sol", "alpha", "G"));
        var star = ledger.get("sol");
        assertTrue(ledger.bind(star, 0, new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER));
        assertTrue(star.station.account.upgrade(6));
        return star.station;
    }

    private static HelioliftPorts.Energy port(HelioliftStore store, Station station) {
        return new HelioliftPorts.Energy(() -> new HelioliftPorts.Connection(store, station, 1));
    }

    private static EnergyHatchPartMachine power(int tier, long amount) {
        var holder = (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (obj, method, args) -> null);
        var power = new EnergyHatchPartMachine(holder, tier, IO.IN, 2);
        assertEquals(amount, power.energyContainer.addEnergy(amount));
        return power;
    }

    private static void transfer(HelioliftStore store, Station station, EnergyHatchPartMachine power) {
        HelioliftHatches.classic(store, station,
                new HelioliftHatches.Attached(List.of(power), () -> true, ignored -> true));
    }

    @Test void wholePacketAndRefundSurviveStatusAndStoreRoundTrips() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = unified(store);
            var energy = port(store, s);
            assertEquals(1L << 31, MAX);
            assertEquals(MAX, energy.getInputVoltage());
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, MAX + 1, 1));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.WEST, MAX, 1));
            assertEquals(1, energy.acceptEnergyFromNetwork(Direction.EAST, MAX, Long.MAX_VALUE));
            assertEquals(MAX, s.account.balance(EU));
            var snapshot = HelioliftObservationTest.status(store.ledger.get("sol"),
                    new HelioliftObservation().read(1, s.site.all), 1);
            assertEquals(MAX, snapshot.detail().receipt().accepted());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(directory)) {
            var s = store.ledger.get("sol").station;
            var energy = port(store, s);
            assertEquals(MAX, s.exchange.receipt(s.connection).quantity());
            assertEquals(MAX, energy.getEnergyStored());
            assertEquals(0, energy.changeEnergy(-MAX));
            s.account.pause();
            s.refund = true;
            assertEquals(-MAX, energy.changeEnergy(-MAX));
            assertEquals(0, energy.changeEnergy(-MAX));
            assertEquals(MAX, s.account.refunded(EU));
            assertEquals(0, s.account.balance(EU));
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(directory)) {
            var s = store.ledger.get("sol").station;
            assertEquals("REFUND", s.exchange.receipt(s.connection).flow());
            assertEquals(MAX, s.exchange.receipt(s.connection).accepted());
            assertEquals(0, s.account.balance(EU));
        }
    }

    @Test void legacyStationsAndNonEuReceiptsKeepTheirExactOldLimits() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = bind(store.ledger, Tier.O);
            assertTrue(s.account.upgrade(1));
            var energy = port(store, s);
            assertEquals(134_217_728L, energy.getInputVoltage());
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, OPV, 1));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, MAX, 1));
            assertThrows(IllegalArgumentException.class, () -> s.exchange.begin(s, Flow.SUPPLY, EU.ordinal(), MAX));
            assertFalse(s.exchange.busy());
            assertEquals(Integer.MAX_VALUE, energy.changeEnergy(MAX));
            var saved = s.exchange.save();
            saved.getCompound("Last").putLong("Quantity", MAX);
            var tampered = HelioliftExchange.load(saved, s.account);
            assertThrows(IllegalArgumentException.class, () -> tampered.validate(s));
            for (var flow : List.of(Flow.SUPPLY, Flow.REFUND)) {
                assertThrows(IllegalArgumentException.class,
                        () -> new HelioliftExchange.Ticket(s.id, s.connection, 1, flow, WATER.ordinal(), MAX));
                assertThrows(IllegalArgumentException.class,
                        () -> new HelioliftExchange.Ticket(s.id, s.connection, 1, flow, EU.ordinal(), MAX + 1));
            }
        }
    }

    @Test void opvAndMaxInputsShareTheSameBufferAndCannotWithdrawRefundsTwice() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = unified(store);
            var energy = port(store, s);
            assertEquals(4, energy.acceptEnergyFromNetwork(Direction.EAST, OPV, 64));
            var opv = power(GTValues.OpV, OPV);
            var max = power(GTValues.MAX, MAX);
            transfer(store, s, opv);
            transfer(store, s, max);
            assertEquals(0, opv.energyContainer.getEnergyStored());
            assertEquals(0, max.energyContainer.getEnergyStored());
            long received = MAX + 5 * OPV;
            assertEquals(received, s.account.balance(EU));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, MAX, 1));
            assertEquals(received, s.account.balance(EU));
            s.account.pause();
            s.refund = true;
            transfer(store, s, max);
            assertEquals(MAX, max.energyContainer.getEnergyStored());
            assertEquals(-MAX, energy.changeEnergy(-MAX));
            transfer(store, s, opv);
            assertEquals(OPV, opv.energyContainer.getEnergyStored());
            assertEquals(0, energy.changeEnergy(-MAX));
            assertEquals(received, s.account.refunded(EU));
            assertEquals(0, s.account.balance(EU));
        }
    }

    private static void leaveUnpaid(Station s, long amount) {
        var a = s.account;
        long paid = a.getPrice().powerBill(a.getTarget()) - amount;
        while (a.getPaidConstruction() < paid) {
            for (var key : LiftSupply.values()) {
                long n = a.room(key);
                if (key == EU) n = Math.min(n, paid - a.imported(EU));
                if (n > 0) a.deposit(key, n);
            }
            assertTrue(a.tick(a.getLastStep() + 1, s.site.all, 0, ignored -> false) > 0);
        }
        assertEquals(0, a.balance(EU));
    }

    @Test void finalPacketKeepsRefundableSurplusAndRejectsAnotherPacketOrHatch() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = unified(store);
            leaveUnpaid(s, 17);
            var energy = port(store, s);
            var hatch = power(GTValues.MAX, MAX);
            assertEquals(1, energy.acceptEnergyFromNetwork(Direction.EAST, OPV, 64));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, OPV, 64));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, MAX, 1));
            assertEquals(0, energy.changeEnergy(MAX));
            transfer(store, s, hatch);
            assertEquals(MAX, hatch.energyContainer.getEnergyStored());
            assertEquals(OPV, energy.getEnergyCapacity());
            assertEquals(OPV, s.account.balance(EU));
            assertEquals(17, s.account.tick(s.account.getLastStep() + 1, s.site.all, 0, ignored -> false));
            assertEquals(6, s.account.getUnlocked());
            assertEquals(OPV - 17, s.account.balance(EU));
            s.refund = true;
            assertEquals(17 - OPV, energy.changeEnergy(-MAX));
            assertEquals(0, s.account.balance(EU));
            s.account.check();
        }
    }

    @Test void physicalAndDirectDepositsAreExactAndFenceSubsequentWholePackets() throws IOException {
        try (var store = HelioliftStore.open(directory)) {
            var s = unified(store);
            leaveUnpaid(s, 17);
            var energy = port(store, s);
            var hatch = power(GTValues.MAX, MAX);
            assertEquals(5, energy.changeEnergy(5));
            transfer(store, s, hatch);
            assertEquals(MAX - 12, hatch.energyContainer.getEnergyStored());
            assertEquals(17, s.account.balance(EU));
            assertEquals(0, energy.acceptEnergyFromNetwork(Direction.EAST, MAX, 1));
            assertEquals(0, energy.changeEnergy(MAX));
            assertEquals(17, s.account.tick(s.account.getLastStep() + 1, s.site.all, 0, ignored -> false));
            assertEquals(0, s.account.balance(EU));
            s.account.check();
        }
    }
}
